package com.tavro.player

/**
 * What a platform engine can actually do, declared up front so the UI and
 * failover policy never guess. The UI hides/disables what is absent instead
 * of offering a control that silently does nothing.
 */
data class PlayerCapabilities(
    val pictureInPicture: Boolean,
    val dialogueBoost: Boolean,
    val nightModeDrc: Boolean,
    val decoderModeSelection: Boolean,
    val subtitleStyling: Boolean,
    /** Separate audio stream merged with the video stream (hero trailers). */
    val separateAudioStream: Boolean,
    val drm: DrmCapabilities,
)

/**
 * DRM reality per engine, stated plainly:
 *
 *  - Android engine: Widevine, PlayReady and ClearKey (licence URL or local
 *    keys) are all playable.
 *  - iOS engine: Widevine and PlayReady are impossible (no CDM exists for
 *    them on iOS; FairPlay would need a different engine plus a licence
 *    server the sources do not offer). ClearKey works only with locally
 *    supplied keys, and not inside HLS. Those sources must fail fast with
 *    [PlayerErrorKind.DRM_UNSUPPORTED] so failover picks another server.
 */
data class DrmCapabilities(
    val widevine: Boolean,
    val playReady: Boolean,
    val fairPlay: Boolean,
    /** ClearKey when the keys themselves are supplied locally. */
    val clearKeyLocalKeys: Boolean,
    /** ClearKey when only a licence URL is supplied. */
    val clearKeyLicenseUrl: Boolean,
    /** ClearKey inside an HLS stream (separate from DASH/progressive). */
    val clearKeyInHls: Boolean,
) {
    companion object {
        /** No DRM at all — the safe default for fakes and unknown engines. */
        val NONE: DrmCapabilities = DrmCapabilities(
            widevine = false,
            playReady = false,
            fairPlay = false,
            clearKeyLocalKeys = false,
            clearKeyLicenseUrl = false,
            clearKeyInHls = false,
        )
    }
}

/** Outcome of checking a source's DRM against an engine before loading. */
sealed interface DrmSupportDecision {
    data object Supported : DrmSupportDecision
    data class Unsupported(val error: PlayerError) : DrmSupportDecision
}

/**
 * Pure, engine-independent DRM gate. Every implementation runs this (or its
 * exact equivalent) at the top of `load`, and the ViewModel may run it
 * earlier still — e.g. to rank a playable server above an unplayable one
 * before the user ever taps play.
 */
object PlayerDrmSupport {

    fun evaluate(
        capabilities: DrmCapabilities,
        drm: PlayerDrm?,
        container: PlayerContainer,
    ): DrmSupportDecision {
        if (drm == null) return DrmSupportDecision.Supported

        val supported = when (drm.scheme) {
            DrmScheme.WIDEVINE -> capabilities.widevine
            DrmScheme.PLAYREADY -> capabilities.playReady
            DrmScheme.FAIRPLAY -> capabilities.fairPlay
            DrmScheme.CLEARKEY -> clearKeySupported(capabilities, drm, container)
            DrmScheme.UNKNOWN -> false
        }
        if (supported) return DrmSupportDecision.Supported

        val schemeName = drm.rawScheme ?: drm.scheme.name.lowercase()
        return DrmSupportDecision.Unsupported(
            PlayerError(
                kind = PlayerErrorKind.DRM_UNSUPPORTED,
                message = "This source requires $schemeName DRM, which this player cannot play.",
                platformCode = "drm_unsupported:$schemeName",
            ),
        )
    }

    private fun clearKeySupported(
        capabilities: DrmCapabilities,
        drm: PlayerDrm,
        container: PlayerContainer,
    ): Boolean {
        val hasLocalKeys = drm.clearKeys.isNotEmpty()
        val keyPathOk = when {
            hasLocalKeys -> capabilities.clearKeyLocalKeys
            !drm.licenseUrl.isNullOrBlank() -> capabilities.clearKeyLicenseUrl
            else -> false
        }
        if (!keyPathOk) return false
        // An HLS container is only a problem for engines that cannot decrypt
        // ClearKey inside HLS; AUTO is given the benefit of the doubt and
        // will surface as a normal playback error if it turns out to be HLS.
        if (container == PlayerContainer.HLS && !capabilities.clearKeyInHls) return false
        return true
    }
}
