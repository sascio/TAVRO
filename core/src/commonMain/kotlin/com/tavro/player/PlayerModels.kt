package com.tavro.player

/**
 * TAVRO common player API — request/state models.
 *
 * This file (and the whole `com.tavro.player` package in `:core`
 * commonMain) defines the contract that the Android engine (Media3
 * ExoPlayer, slice S1: details hero) and the future iOS engine will both
 * implement, so home/details/player screens convert once against this API
 * instead of once per platform. The package was designed in the player API
 * design round; it lives in `:core` because `:core` is the KMP module.
 *
 * Every field here exists because a current TAVRO surface needs it:
 *  - fullscreen player (`PlayerViewModel` / `PlayerUiState` on Android),
 *  - home hero preview, details hero trailer and ambient backdrop
 *    (the three trailer surfaces, all repeat-off, mute-driven, tap-to-mute),
 *  - smart failover between servers, which stays a ViewModel policy: the
 *    engine only reports a typed error plus a suggested action.
 *
 * Deliberately NOT in this API (stays above or below it):
 *  - server/quality ranking, episode selection, skip intro/outro, sleep
 *    timer, screen lock, gestures, external subtitle search — UI/ViewModel
 *    policy that is engine-independent and moves to common code as-is;
 *  - sequential-stream extraction, disguised-HLS handling, custom extractors,
 *    ASS parsing — Android engine internals that the iOS engine does not
 *    need; they stay behind the Android implementation;
 *  - cast, external-player launch, downloads — separate features with their
 *    own platform story, not playback-engine commands.
 */

/**
 * Which TAVRO surface a player instance serves. One controller instance per
 * surface; the platform factory creates it for a mode because the engines
 * configure themselves differently per mode (buffering, audio session,
 * whether picture-in-picture or lock-screen metadata apply at all).
 */
enum class PlaybackMode {
    /** Fullscreen player screen. */
    MAIN,

    /** Home hero carousel autoplay preview (muted, short cap, artwork-led). */
    HERO_HOME,

    /** Details hero trailer (mute orb + tap-anywhere-to-mute). */
    HERO_DETAILS,

    /** Details ambient backdrop (muted, volume fades, purely decorative). */
    AMBIENT,
}

/** Container/protocol hint, mirroring TAVRO's existing `StreamContainer`. */
enum class PlayerContainer {
    AUTO,
    HLS,
    DASH,
    MP4,
    MKV,
    WEBM,
    TS,

    /** Loopback URL served by TAVRO's own P2P engine; to the player it is just a URL. */
    P2P,
}

/**
 * How aggressively the engine should chase the first frame.
 *
 * [FAST_START] is the hero fast-start behaviour (small buffer before first
 * frame); [FAST_START_INSTANT] is its "Instant" setting variant — the
 * smallest viable buffer, accepting a higher stall risk, used when the
 * hero delay is zero. The two are distinct because the shipped Android
 * surfaces buffer differently for instant vs delayed heroes, and the
 * contract must not silently change either. [STANDARD] is normal VOD/live
 * buffering. Each engine maps this to its own knobs (load control on
 * Android, demuxer cache on iOS); the UI never sees those knobs.
 */
enum class BufferingProfile {
    STANDARD,
    FAST_START,
    FAST_START_INSTANT,
}

/** TAVRO's existing aspect modes, unchanged. */
enum class PlayerAspectRatioMode {
    FIT,
    ZOOM,
    FIXED_16_9,
    STRETCH,
}

/** TAVRO's existing dialogue-boost levels, unchanged. */
enum class DialogueBoostLevel(val gainDb: Int) {
    OFF(0),
    LOW(3),
    MEDIUM(6),
    HIGH(9),
}

/** TAVRO's existing decoder preference setting. */
enum class PlayerDecoderMode {
    AUTO,
    HARDWARE,
    SOFTWARE,
}

/** DRM scheme of a source, as reported by TAVRO's providers. */
enum class DrmScheme {
    WIDEVINE,
    PLAYREADY,
    CLEARKEY,
    FAIRPLAY,
    UNKNOWN,
}

/**
 * DRM attached to a source. Mirrors the shape TAVRO already receives
 * (`scheme` + `licenseUrl` + `headers` + local `clearKeys`); [scheme] is
 * typed here so support can be decided before any network traffic.
 */
data class PlayerDrm(
    val scheme: DrmScheme,
    val licenseUrl: String? = null,
    val headers: Map<String, String> = emptyMap(),
    /** Locally available ClearKey key-id -> key pairs, hex encoded. */
    val clearKeys: Map<String, String> = emptyMap(),
    /** Raw scheme string when [scheme] is [DrmScheme.UNKNOWN], for diagnostics. */
    val rawScheme: String? = null,
)

/** An external (sidecar) subtitle the UI resolved and wants attached. */
data class ExternalSubtitle(
    val id: String,
    val url: String,
    val language: String? = null,
    val label: String? = null,
    /** "srt", "vtt", "ass", "ssa", "ttml" — the formats TAVRO already maps. */
    val format: String? = null,
    val headers: Map<String, String> = emptyMap(),
)

/**
 * Display metadata for lock-screen / system playback UI. Only the main
 * player sets this; hero surfaces leave it null so a muted preview never
 * claims the system now-playing slot.
 */
data class PlaybackMetadata(
    val title: String,
    val episodeTitle: String? = null,
    val artworkUrl: String? = null,
)

/**
 * One load instruction. A new [TavroPlayer.load] replaces whatever was
 * playing; server switching and failover are just another load issued by
 * the ViewModel, which keeps position continuity policy above the engine.
 */
data class PlaybackRequest(
    val url: String,
    /**
     * Separate audio stream to merge with [url] (hero trailer adaptive
     * video+audio pair). Null for normal sources with muxed audio.
     */
    val audioUrl: String? = null,
    val container: PlayerContainer = PlayerContainer.AUTO,
    /** Request headers the source needs (Referer / Origin / User-Agent). */
    val headers: Map<String, String> = emptyMap(),
    /**
     * Response headers to present to the demuxer as if the server sent them.
     * Android honours this in its data-source layer; an engine that cannot
     * may ignore it, so sources must not depend on it for correctness.
     */
    val responseHeaders: Map<String, String> = emptyMap(),
    /** Inline manifest body when the provider already fetched it. */
    val manifestContent: String? = null,
    val isLive: Boolean = false,
    /** True when [url] is a local file (downloaded media) rather than remote. */
    val isLocalFile: Boolean = false,
    val drm: PlayerDrm? = null,
    val externalSubtitles: List<ExternalSubtitle> = emptyList(),
    /** Resume position; 0 starts from the beginning (or live edge). */
    val startPositionMs: Long = 0L,
    val autoPlay: Boolean = true,
    val startMuted: Boolean = false,
    val bufferingProfile: BufferingProfile = BufferingProfile.STANDARD,
    /**
     * Hint: fetch media in bounded range chunks instead of one long
     * connection (hero trailer streams throttle otherwise on Android).
     * A hint, not a guarantee — an engine without a data-source hook may
     * ignore it and rely on its own HTTP range behaviour.
     */
    val preferRangeChunkedTransfer: Boolean = false,
    /**
     * Hero preview cap: pause and report [PlayerEvent.PreviewCapReached]
     * once playback position reaches this many milliseconds. Null = no cap.
     * The cap value itself is UI policy (home preview uses a short cap);
     * the engine only enforces it so a backgrounded preview cannot run on.
     */
    val previewCapMs: Long? = null,
    val metadata: PlaybackMetadata? = null,
) {
    companion object {
        /**
         * The hero-trailer shape shared by home preview, details hero and
         * ambient backdrop: autoplay, start muted (the shared mute state is
         * applied by the UI right after load), repeat off, fast start (instant variant when the hero delay is zero),
         * chunked-transfer hint on, adaptive audio pair supported.
         */
        fun heroTrailer(
            url: String,
            audioUrl: String? = null,
            startMuted: Boolean = true,
            instantStart: Boolean = true,
            previewCapMs: Long? = null,
            headers: Map<String, String> = emptyMap(),
        ): PlaybackRequest = PlaybackRequest(
            url = url,
            audioUrl = audioUrl,
            headers = headers,
            autoPlay = true,
            startMuted = startMuted,
            bufferingProfile = if (instantStart) BufferingProfile.FAST_START_INSTANT else BufferingProfile.FAST_START,
            preferRangeChunkedTransfer = true,
            previewCapMs = previewCapMs,
        )
    }
}

/** An audio rendition the engine found in the current source. */
data class PlayerAudioTrack(
    val id: String,
    val label: String,
    val language: String? = null,
    val isSelected: Boolean = false,
)

/** Where a subtitle track came from. */
enum class SubtitleOrigin {
    EMBEDDED,
    EXTERNAL,
}

/** A subtitle rendition the engine can show for the current source. */
data class PlayerSubtitleTrack(
    val id: String,
    val label: String,
    val language: String? = null,
    val origin: SubtitleOrigin = SubtitleOrigin.EMBEDDED,
    val isSelected: Boolean = false,
)

/**
 * One in-stream video rendition for the quality sheet.
 *
 * Scope note: TAVRO's quality sheet also lists entries that switch servers.
 * Those are ViewModel entries merged into the same list UI-side; the engine
 * only ever reports renditions inside the current stream, with [AUTO_ID]
 * representing adaptive selection.
 */
data class PlayerVideoQuality(
    val id: String,
    val label: String,
    val height: Int? = null,
    val bitrate: Int? = null,
    val isAuto: Boolean = false,
    val isSelected: Boolean = false,
) {
    companion object {
        const val AUTO_ID: String = "auto"
    }
}

/**
 * Subtitle appearance the settings UI controls. The engine renders
 * subtitles (custom caption view on Android, native rendering on iOS);
 * cue-level rendering is deliberately not part of this API. Engines that
 * cannot honour a field ignore it — see [PlayerCapabilities.subtitleStyling].
 */
data class SubtitleStyle(
    val sizeSp: Int = 18,
    /** ARGB colour, e.g. 0xFFFFFFFF for white. */
    val colorArgb: Long = 0xFFFFFFFFL,
    val backgroundEnabled: Boolean = false,
    val outlineEnabled: Boolean = true,
)

/** Coarse playback phase for UI state; finer detail lives in [PlayerState]. */
enum class PlaybackPhase {
    IDLE,
    LOADING,
    BUFFERING,
    /** Ready and intentionally paused (or autoplay off). */
    PAUSED,
    PLAYING,
    ENDED,
    ERROR,
}

/**
 * Immutable snapshot of everything the UI renders from. The engine owns and
 * updates it; the UI never writes it. One-shot happenings are additionally
 * delivered as [PlayerEvent]s, but anything the UI must not miss (error,
 * ended, first frame, tracks) is also present here, so a late subscriber
 * can render correctly from state alone.
 */
data class PlayerState(
    val phase: PlaybackPhase = PlaybackPhase.IDLE,
    /** User intent: true while playback should be running, even if buffering. */
    val playWhenReady: Boolean = false,
    val positionMs: Long = 0L,
    /** Null when unknown yet, or for live streams without a seekable window. */
    val durationMs: Long? = null,
    val bufferedPositionMs: Long = 0L,
    val isLive: Boolean = false,
    val isSeekable: Boolean = false,
    val speed: Float = 1.0f,
    val muted: Boolean = false,
    /** Engine volume 0f..1f, independent of [muted]. */
    val volume: Float = 1.0f,
    val aspectRatioMode: PlayerAspectRatioMode = PlayerAspectRatioMode.FIT,
    /** True once a frame of the current load has actually been rendered. */
    val firstFrameRendered: Boolean = false,
    val videoWidth: Int? = null,
    val videoHeight: Int? = null,
    val audioTracks: List<PlayerAudioTrack> = emptyList(),
    val subtitleTracks: List<PlayerSubtitleTrack> = emptyList(),
    /** Null = subtitles off. */
    val selectedSubtitleId: String? = null,
    val subtitleDelayMs: Long = 0L,
    val qualities: List<PlayerVideoQuality> = emptyList(),
    val isInPictureInPicture: Boolean = false,
    val error: PlayerError? = null,
) {
    val isPlaying: Boolean get() = phase == PlaybackPhase.PLAYING
    val isBuffering: Boolean
        get() = phase == PlaybackPhase.LOADING || phase == PlaybackPhase.BUFFERING
}

/** What the UI/ViewModel should sensibly do about an error. */
enum class PlayerErrorAction {
    /** Try the next server/source candidate (smart failover). */
    TRY_NEXT_SOURCE,

    /** Retrying the same source may succeed. */
    RETRY_SAME_SOURCE,

    /** Nothing automatic; show the message. */
    SHOW_MESSAGE,
}

enum class PlayerErrorKind {
    /** This platform/engine cannot play this DRM scheme at all. */
    DRM_UNSUPPORTED,

    /** DRM is supported but the licence request/decryption failed. */
    DRM_LICENSE_FAILED,
    NETWORK,
    HTTP,
    CONTAINER_UNSUPPORTED,
    CODEC_UNSUPPORTED,
    DECODER_FAILED,
    UNKNOWN,
}

/**
 * Typed playback error. [message] is diagnostic, not user copy — the UI maps
 * [kind] to its own wording. [suggestedAction] is the engine's advice;
 * failover policy (how many servers to burn through, when to stop) remains
 * the ViewModel's decision.
 */
data class PlayerError(
    val kind: PlayerErrorKind,
    val message: String,
    val httpStatusCode: Int? = null,
    /** Platform/engine error code as a string, for logs only. */
    val platformCode: String? = null,
) {
    val suggestedAction: PlayerErrorAction
        get() = when (kind) {
            // Another server may serve the same title without this DRM or
            // in a container/codec this engine handles.
            PlayerErrorKind.DRM_UNSUPPORTED,
            PlayerErrorKind.CONTAINER_UNSUPPORTED,
            PlayerErrorKind.CODEC_UNSUPPORTED,
            -> PlayerErrorAction.TRY_NEXT_SOURCE

            PlayerErrorKind.NETWORK,
            PlayerErrorKind.HTTP,
            PlayerErrorKind.DRM_LICENSE_FAILED,
            PlayerErrorKind.DECODER_FAILED,
            -> PlayerErrorAction.RETRY_SAME_SOURCE

            PlayerErrorKind.UNKNOWN -> PlayerErrorAction.SHOW_MESSAGE
        }
}

/**
 * One-shot happenings. Delivery is best-effort notification: state already
 * carries the durable facts, so missing an event never corrupts the UI.
 */
sealed interface PlayerEvent {
    /** First frame of the current load rendered — hero artwork can crossfade out. */
    data object FirstFrameRendered : PlayerEvent

    /** Playback reached the end (repeat is always off in TAVRO surfaces). */
    data object Ended : PlayerEvent

    /** Hero preview cap hit; engine has paused. UI restores artwork. */
    data object PreviewCapReached : PlayerEvent

    data class ErrorOccurred(val error: PlayerError) : PlayerEvent

    /** Audio/subtitle/quality lists changed; read them from state. */
    data object TracksChanged : PlayerEvent

    data class PictureInPictureChanged(val isInPictureInPicture: Boolean) : PlayerEvent
}

/**
 * Result of a [TavroPlayer.load] call. Rejection is synchronous and happens
 * before any network traffic — most importantly for DRM this platform
 * cannot play, so failover to the next server is instant instead of after
 * a licence timeout. Accepted loads can still fail later via state/events.
 */
sealed interface PlayerLoadOutcome {
    data object Accepted : PlayerLoadOutcome
    data class Rejected(val error: PlayerError) : PlayerLoadOutcome
}
