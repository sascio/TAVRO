// Expert BA round13 (sascio): pure decisions lifted verbatim from
// :app PlayerBottomControls (PlayerControls.kt L1610-2289) so they
// are commonTest-pinnable. Base head 2729f09 (Big11). Semantics are
// app-identical; only the composition stays in
// PlayerBottomControlsCommon. No android/media3. Compile
// UNVERIFIED; CI is the gate.
package com.tavro.ui.player

/** Metadata-strip visibility decision (app L1727-1731). */
data class PlayerBottomMetadata(
    val hasRating: Boolean,
    val hasContentRating: Boolean,
    val topGenres: List<String>,
    val hasGenres: Boolean,
    val hasLogo: Boolean
) {
    /** Genres render only when no logo occupies the strip (app L1796). */
    val showGenres: Boolean get() = !hasLogo && hasGenres

    /** Dot separator before genres (app L1797-1799). */
    val showGenreDot: Boolean get() = showGenres && (hasContentRating || hasRating)
}

fun playerBottomMetadata(
    rating: String?,
    contentRating: String?,
    genres: List<String>,
    logoUrl: String?
): PlayerBottomMetadata {
    val topGenres = genres.filter { it.isNotBlank() }.take(2)
    return PlayerBottomMetadata(
        hasRating = !rating.isNullOrBlank(),
        hasContentRating = !contentRating.isNullOrBlank(),
        topGenres = topGenres,
        hasGenres = topGenres.isNotEmpty(),
        hasLogo = !logoUrl.isNullOrBlank()
    )
}

/** Collapsed aspect-pill label (app L1840-1845). Note: ZOOM reads
 * "Fill" here, not AspectRatioMode.label's "Zoom (Fill)". */
fun playerAspectPillLabel(mode: AspectRatioMode): String = when (mode) {
    AspectRatioMode.FIT -> "Fit"
    AspectRatioMode.ZOOM -> "Fill"
    AspectRatioMode.FIXED_16_9 -> "16:9"
    AspectRatioMode.STRETCH -> "Stretch"
}

/** Speed accordion options (app L2035), app order preserved. */
val PlayerSpeedOptions: List<Float> = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

/** Expanded speed-option label (app L2038): 1.0f is "1x", not "1.0x". */
fun playerSpeedOptionLabel(speed: Float): String =
    if (speed == 1.0f) "1x" else "${speed}x"

/** Collapsed speed-pill label (app L1971): null at 1.0f means the
 * caller shows the localized player_speed string instead. */
fun playerSpeedPillLabel(playbackSpeed: Float): String? =
    if (playbackSpeed == 1.0f) null else "${playbackSpeed}x"

/** Decoder pill running-software decision (app L2098-2099). */
fun playerDecoderIsRunningSoftware(
    mode: VideoDecoderMode,
    activeVideoDecoderName: String?
): Boolean = mode == VideoDecoderMode.SOFTWARE ||
    (activeVideoDecoderName != null &&
        VideoDecoderSelectorPolicy.isSoftwareCodecName(activeVideoDecoderName))

/** Decoder collapsed label (app L2100-2105): explicit mode wins,
 * AUTO follows the actually-running codec. */
fun playerDecoderCollapsedLabel(
    mode: VideoDecoderMode,
    isRunningSoftware: Boolean
): String = when {
    mode == VideoDecoderMode.SOFTWARE -> "SW"
    mode == VideoDecoderMode.HARDWARE -> "HW"
    isRunningSoftware -> "SW"
    else -> "HW"
}
