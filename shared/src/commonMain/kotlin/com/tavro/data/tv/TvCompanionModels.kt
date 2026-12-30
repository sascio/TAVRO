// Widened model staging (LOCAL, sascio, 2026-12-30). Compile UNVERIFIED.
// Source: local branch copy kmp/ios-player-engine (hash vs main UNVERIFIED — re-verify before combine).
// commonMain-safe transforms only: @Immutable/Room annotations dropped, File->String path,
// System.currentTimeMillis() default -> 0L (caller sets), java.net logic excluded. Fields/defaults otherwise exact.
package com.tavro.data.tv

import kotlinx.serialization.Serializable

// EXCLUDED (java.net.URI/URLDecoder, platform logic): TvPairUriParser, TvHandoffSanitizer, TvEndpointParser — fetch/port separately.

object TvCompanionProtocol {
    const val PROTOCOL_VERSION: Int = 2
    const val MDNS_SERVICE_TYPE: String = "_tavro._tcp."
    const val DEFAULT_PORT: Int = 47831
    const val UDP_DISCOVERY_PORT: Int = 47832
    const val UDP_DISCOVER_MAGIC: String = "TAVRO_DISCOVER_V1"
    const val UDP_ANNOUNCE_MAGIC: String = "TAVRO_TV_V1"
    const val QR_URI_SCHEME: String = "tavro-tv"
    const val QR_URI_HOST: String = "pair"

    // Legacy upstream wire values: TAVRO keeps interop with already-released
    // companion TV installs (QR pairing links, UDP discovery, mDNS browsing).
    const val LEGACY_MDNS_SERVICE_TYPE: String = "_euthopiar._tcp."
    const val LEGACY_UDP_DISCOVER_MAGIC: String = "EUTHOPIAR_DISCOVER_V1"
    const val LEGACY_UDP_ANNOUNCE_MAGIC: String = "EUTHOPIAR_TV_V1"
    const val LEGACY_QR_URI_SCHEME: String = "euthopiar-tv"

    fun formatEpisodeTag(seasonNumber: Int?, episodeNumber: Int?): String? {
        val e = episodeNumber?.takeIf { it > 0 } ?: return null
        val s = seasonNumber?.takeIf { it > 0 }
        return if (s != null) "S$s E$e" else "E$e"
    }
}

enum class TvConnectionState {
    DISCONNECTED,
    CONNECTING,
    RECONNECTING,
    CONNECTED,
    ERROR
}

enum class TvRemoteMode {
    DPAD,
    TOUCHPAD
}

@Serializable
data class TvDevice(
    val id: String,
    val name: String,
    val host: String,
    val port: Int = TvCompanionProtocol.DEFAULT_PORT,
    val appVersion: String? = null,
    val isPaired: Boolean = false,
    val lastSeenMs: Long = 0L // was System.currentTimeMillis(); caller/clock sets
)

@Serializable
data class TvPairRequest(
    val pin: String,
    val deviceName: String,
    val protocolVersion: Int = TvCompanionProtocol.PROTOCOL_VERSION
)

@Serializable
data class TvPairResponse(
    val ok: Boolean = false,
    val token: String = "",
    val tvId: String = "",
    val tvName: String = "",
    val error: String? = null
)

@Serializable
data class TvHandoffPayload(
    val action: String = "play",
    val mediaId: String,
    val title: String,
    val mediaType: String,
    val provider: String? = null,
    val episodeData: String? = null,
    val episodeTitle: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val streamUrl: String? = null,
    val streamHeaders: Map<String, String> = emptyMap(),
    val isM3u8: Boolean = false,
    val subtitleUrl: String? = null,
    val subtitleLabel: String? = null,
    val profileId: String = "default_user"
)

@Serializable
data class TvRemoteCommand(
    val command: String,
    val valueMs: Long? = null,
    val text: String? = null,
    val key: String? = null
)

@Serializable
data class TvNowPlayingState(
    val isPlaying: Boolean = false,
    val mediaId: String? = null,
    val title: String? = null,
    val episodeTitle: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val posterUrl: String? = null,
    val activeInputFocused: Boolean = false,
    val currentInputHint: String? = null
)

@Serializable
data class TvConfigPushPayload(
    val repoUrls: List<String> = emptyList(),
    val stremioAddonUrls: List<String> = emptyList(),
    val activeDebridProvider: String? = null,
    val realDebridApiKey: String? = null,
    val allDebridApiKey: String? = null,
    val torBoxApiKey: String? = null,
    val debridEnabled: Boolean? = null
)

@Serializable
data class TvWsEnvelope(
    val type: String,
    val status: TvNowPlayingState? = null,
    val command: TvRemoteCommand? = null,
    val error: String? = null
)

@Serializable
data class TvUdpProbePacket(
    val magic: String = TvCompanionProtocol.UDP_DISCOVER_MAGIC,
    val nonce: String = ""
)

@Serializable
data class TvUdpReplyPacket(
    val magic: String = "",
    val tvId: String = "",
    val tvName: String = "",
    val port: Int = TvCompanionProtocol.DEFAULT_PORT,
    val version: String? = null,
    val protocolVersion: Int = 1
)

@Serializable
data class TvInfoResponse(
    val ok: Boolean = false,
    val tvId: String = "",
    val tvName: String = "",
    val port: Int = TvCompanionProtocol.DEFAULT_PORT,
    val appVersion: String? = null,
    val protocolVersion: Int = 1
)

data class TvPairUriData(
    val host: String,
    val port: Int,
    val pin: String,
    val tvName: String? = null
)

sealed interface TvPairEvent {
    data class Paired(val tv: TvDevice, val autoPairedViaQr: Boolean) : TvPairEvent
    data class Failed(val message: String, val hostPort: String?) : TvPairEvent
}
