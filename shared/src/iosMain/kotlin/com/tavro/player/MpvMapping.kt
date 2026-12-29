package com.tavro.player

/** One row of mpv's `track-list`, read via indexed sub-properties. */
internal data class MpvTrackEntry(
    val id: Long,
    val type: String,
    val title: String? = null,
    val lang: String? = null,
    val selected: Boolean = false,
    val external: Boolean = false,
    val demuxHeight: Int? = null,
    val demuxBitrate: Int? = null,
    val externalFilename: String? = null,
)

internal data class MappedTracks(
    val audioTracks: List<PlayerAudioTrack>,
    val subtitleTracks: List<PlayerSubtitleTrack>,
    val qualities: List<PlayerVideoQuality>,
    val selectedSubtitleId: String?,
)

/** Pure mpv track-list -> API models mapping (Phase 4), unit-tested. */
internal object MpvMapping {

    fun mapTracks(entries: List<MpvTrackEntry>, autoSelected: Boolean = false): MappedTracks {
        val audio = entries.filter { it.type == "audio" }.map {
            PlayerAudioTrack(
                id = it.id.toString(),
                label = it.title?.takeIf { t -> t.isNotBlank() }
                    ?: it.lang?.takeIf { l -> l.isNotBlank() }
                    ?: "Audio ${it.id}",
                language = it.lang,
                isSelected = it.selected,
            )
        }
        val subtitles = entries.filter { it.type == "sub" }.map {
            PlayerSubtitleTrack(
                id = it.id.toString(),
                label = it.title?.takeIf { t -> t.isNotBlank() }
                    ?: it.lang?.takeIf { l -> l.isNotBlank() }
                    ?: "Subtitle ${it.id}",
                language = it.lang,
                origin = if (it.external) SubtitleOrigin.EXTERNAL else SubtitleOrigin.EMBEDDED,
                isSelected = it.selected,
            )
        }
        val video = entries.filter { it.type == "video" }
            .sortedByDescending { it.demuxHeight ?: 0 }
        val qualities = buildList {
            if (video.size > 1) {
                add(
                    PlayerVideoQuality(
                        id = PlayerVideoQuality.AUTO_ID,
                        label = "Auto",
                        isAuto = true,
                        isSelected = autoSelected,
                    ),
                )
            }
            video.forEach {
                add(
                    PlayerVideoQuality(
                        id = it.id.toString(),
                        label = it.demuxHeight?.takeIf { h -> h > 0 }?.let { h -> "${h}p" }
                            ?: it.title?.takeIf { t -> t.isNotBlank() }
                            ?: "Video ${it.id}",
                        height = it.demuxHeight?.takeIf { h -> h > 0 },
                        bitrate = it.demuxBitrate?.takeIf { b -> b > 0 },
                        isSelected = it.selected && !autoSelected,
                    ),
                )
            }
        }
        return MappedTracks(
            audioTracks = audio,
            subtitleTracks = subtitles,
            qualities = qualities,
            selectedSubtitleId = subtitles.firstOrNull { it.isSelected }?.id,
        )
    }

    private val httpStatus = Regex(
        """(?:HTTP error|Server returned|http error|HTTP/\d(?:\.\d)?)\s+(\d{3})|(\d{3})\s+(?:Forbidden|Not Found|Unauthorized|Internal Server Error)""",
    )

    /**
     * mpv end-file/load error -> typed [PlayerError] (Phase 4). Log lines are
     * best-effort evidence (HTTP status lives only there); mpv error codes:
     * -13 loading failed, -14/-15 ao/vo init failed, -17 unknown format,
     * -18 unsupported.
     */
    fun mapError(code: Int, logLines: List<String>, url: String?, mpvMessage: String): PlayerError {
        val logs = logLines.joinToString("\n")
        val status = httpStatus.find(logs)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }?.toIntOrNull()
        val kind = when {
            status != null -> PlayerErrorKind.HTTP
            code == -17 -> PlayerErrorKind.CONTAINER_UNSUPPORTED
            code == -18 -> PlayerErrorKind.CODEC_UNSUPPORTED
            code == -14 || code == -15 -> PlayerErrorKind.DECODER_FAILED
            logs.contains("Invalid data found", ignoreCase = true) ||
                logs.contains("Unknown format", ignoreCase = true) ||
                logs.contains("moov atom not found", ignoreCase = true) ->
                PlayerErrorKind.CONTAINER_UNSUPPORTED
            logs.contains("codec", ignoreCase = true) &&
                (logs.contains("not supported", ignoreCase = true) ||
                    logs.contains("unsupported", ignoreCase = true)) ->
                PlayerErrorKind.CODEC_UNSUPPORTED
            logs.contains("Failed to open", ignoreCase = true) ||
                logs.contains("Connection refused", ignoreCase = true) ||
                logs.contains("Connection reset", ignoreCase = true) ||
                logs.contains("Connection timed out", ignoreCase = true) ||
                logs.contains("Could not resolve", ignoreCase = true) ||
                logs.contains("Name or service not known", ignoreCase = true) ||
                logs.contains("TLS", ignoreCase = true) ||
                logs.contains("timed out", ignoreCase = true) ->
                PlayerErrorKind.NETWORK
            code == -13 && url != null &&
                (url.startsWith("http://") || url.startsWith("https://")) ->
                PlayerErrorKind.NETWORK
            else -> PlayerErrorKind.UNKNOWN
        }
        return PlayerError(
            kind = kind,
            message = "Playback failed: $mpvMessage",
            httpStatusCode = status,
            platformCode = "mpv:$code",
        )
    }
}
