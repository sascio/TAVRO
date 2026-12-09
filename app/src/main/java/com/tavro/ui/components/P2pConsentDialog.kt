package com.tavro.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.tavro.ui.icons.LucideIcons
import dev.chrisbanes.haze.HazeState

/**
 * Frosted-glass Peer-to-Peer network and battery awareness consent dialog.
 * Wraps [TavroGlassDialog] to educate users on decentralized torrent swarm streaming.
 */
@Composable
fun P2pConsentDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    title: String = "P2P Swarm Notice",
    message: String = "Peer-to-peer torrent streaming exchanges video chunks directly with decentralized swarm peers. This utilizes network bandwidth and may increase battery consumption.",
    confirmText: String = "Proceed",
    dismissText: String = "Cancel",
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null
) {
    TavroGlassDialog(
        title = title,
        message = message,
        confirmText = confirmText,
        dismissText = dismissText,
        icon = LucideIcons.Share,
        modifier = modifier,
        hazeState = hazeState,
        onConfirm = onConfirm,
        onDismiss = onDismiss
    )
}
