// Expert BI round15 (sascio): P2pSwarmTelemetryBadge (app
// PlayerControls.kt L991-1032) extracted to commonMain — the last
// un-moved composable in PlayerControls.kt, held by AO/AW/BE only
// because com.tavro.core.p2p.formatP2pSpeed is not in shared.
// Base head 4c43ae4 (Big13: BE unlock/pinch/resume landed).
// Seams verified landed at head:
//  - R.string.* -> Res.string.* (player_torrent_searching and
//    player_torrent_peers_status %1$d/%2$d/%3$s both in
//    commonMain/composeResources values, verified; generated-import
//    naming follows the BE PlayerUnlockPinchResumeCommon precedent).
//  - formatP2pSpeed -> caller-resolved [formatSpeed] seam, default
//    formatP2pSpeedLabel (P2pSwarmTelemetryBadgeLogic, verbatim pure
//    port; the :core formatter is kotlin.math only). Caller may
//    inject its own formatter at wiring time; no core.p2p import,
//    no parser/model semantics moved.
//  - videoOverlayGlass + PlayerTokens.RadiusSmall/RowMeta
//    (PlayerTokensCommon, same package), Dimens.spacing4/8/16,
//    TavroColors.TextWhite72, tabularNumbers — all landed common.
// Body is verbatim from :app except the two seam transforms above.
// Signature keeps the app parameter order (both app call sites,
// PlayerControls L800/L981, use named args); formatSpeed goes after
// modifier so even a positional-modifier caller stays compatible.
// Wiring (not this batch): PlayerCenterClusterCommon and
// BufferingSpinner (PlayerControlsCommon) already expose the
// [below] slot exactly where :app showed this badge; the slot
// caller owns the isP2p condition and the 16dp/spacing12 gap.
// No android/media3/LocalContext, no delegates (no getValue/
// setValue imports). Unwired. Compile UNVERIFIED; CI is the gate.
package com.tavro.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.tabularNumbers
import org.jetbrains.compose.resources.stringResource
import tavro.generated.resources.Res
import tavro.generated.resources.player_torrent_peers_status
import tavro.generated.resources.player_torrent_searching

@Composable
fun P2pSwarmTelemetryBadge(
    phaseLabel: String?,
    peers: Int,
    seeds: Int,
    downloadSpeed: Long,
    modifier: Modifier = Modifier,
    formatSpeed: (Long) -> String = ::formatP2pSpeedLabel
) {
    Box(
        modifier = modifier
            .widthIn(max = 320.dp)
            .videoOverlayGlass(shape = PlayerTokens.RadiusSmall)
            .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing8),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.spacing4)
        ) {
            val phase = phaseLabel ?: stringResource(Res.string.player_torrent_searching)
            Text(
                text = phase,
                style = PlayerTokens.RowMeta.copy(
                    color = Color.White,
                    fontWeight = FontWeight.Medium
                ),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val speedStr = formatSpeed(downloadSpeed)
            Text(
                text = stringResource(Res.string.player_torrent_peers_status, peers, seeds, speedStr),
                style = PlayerTokens.RowMeta.copy(fontSize = 11.sp).tabularNumbers(),
                color = TavroColors.TextWhite72,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
