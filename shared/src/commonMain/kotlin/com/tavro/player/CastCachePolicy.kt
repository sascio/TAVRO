// Expert EJ round33 cast/cache lane (sascio): pure decisions ported
// verbatim from app CastController (370L), StreamingPlaybackCacheManager
// (73L) and YoutubeChunkedDataSourceFactory (162L). Caller-resolved
// strings/numbers only; no platform type, singleton or quality cap.
// Compile/device UNVERIFIED, unwired.
package com.tavro.player

/** App CastDevice shape, renamed so wiring imports stay unambiguous. */
data class DlnaCastDevice(
    val id: String,
    val name: String,
    val location: String,
    val ipAddress: String,
    val deviceType: String = "DLNA / Smart TV",
    val controlUrl: String? = null,
    val isTavroTv: Boolean = false
)

object CastCachePolicy {

    // ---- SSDP discovery (CastController.scanDevices) ----

    const val SSDP_GROUP = "239.255.255.250"
    const val SSDP_PORT = 1900
    const val SSDP_SOCKET_TIMEOUT_MS = 2200
    const val SSDP_SCAN_WINDOW_MS = 2800L
    const val SSDP_BUFFER_BYTES = 4096

    val SSDP_SEARCH_TARGETS = listOf(
        "urn:schemas-upnp-org:device:MediaRenderer:1",
        "urn:schemas-upnp-org:service:AVTransport:1"
    )

    fun ssdpSearchQuery(searchTarget: String): String =
        "M-SEARCH * HTTP/1.1\r\n" +
            "HOST: 239.255.255.250:1900\r\n" +
            "MAN: \"ssdp:discover\"\r\n" +
            "MX: 2\r\n" +
            "ST: $searchTarget\r\n\r\n"

    /** LOCATION header, else the app default for the responder ip. */
    fun ssdpLocation(response: String, ip: String): String =
        response.lines()
            .firstOrNull { it.startsWith("LOCATION:", ignoreCase = true) }
            ?.substringAfter(":")?.trim()
            ?: "http://$ip"

    /** SERVER header, else the app default display name. */
    fun ssdpServerName(response: String, ip: String): String =
        response.lines()
            .firstOrNull { it.startsWith("SERVER:", ignoreCase = true) }
            ?.substringAfter(":")?.trim()
            ?: "Smart TV ($ip)"

    /** Pre-fetch dedupe: same ip AND same location already seen. */
    fun ssdpAlreadySeen(found: List<DlnaCastDevice>, ip: String, location: String): Boolean =
        found.any { it.ipAddress == ip && it.location == location }

    fun discoveredDevice(
        ip: String,
        location: String,
        friendlyName: String?,
        serverName: String,
        controlUrl: String?
    ): DlnaCastDevice = DlnaCastDevice(
        id = "$ip::$location",
        name = friendlyName?.ifBlank { null } ?: serverName,
        location = location,
        ipAddress = ip,
        deviceType = if (controlUrl != null) "DLNA Renderer" else "UPnP / Smart TV",
        controlUrl = controlUrl,
        isTavroTv = false
    )

    /**
     * Post-fetch merge, app verbatim: a new ip appends; a known ip only
     * replaces the first entry that still lacks a control URL, and only
     * when the new sighting has one. Otherwise the list is unchanged.
     */
    fun mergeDiscovered(
        found: List<DlnaCastDevice>,
        device: DlnaCastDevice
    ): List<DlnaCastDevice> {
        if (found.none { it.ipAddress == device.ipAddress }) return found + device
        if (device.controlUrl == null) return found
        val idx = found.indexOfFirst {
            it.ipAddress == device.ipAddress && it.controlUrl == null
        }
        if (idx < 0) return found
        return found.toMutableList().also { it[idx] = device }
    }

    // ---- UPnP description (CastController.parseUpnpDeviceDescription) ----

    fun isHttpLocation(locationUrl: String): Boolean =
        locationUrl.startsWith("http://", ignoreCase = true) ||
            locationUrl.startsWith("https://", ignoreCase = true)

    /**
     * Friendly name + RAW (unresolved, still escaped) AVTransport
     * control URL. Resolving against the location URL stays with the
     * platform actual, exactly where java.net.URI lived in the app.
     */
    fun parseUpnpDescription(xml: String): Pair<String?, String?> {
        if (xml.isBlank()) return null to null
        val friendlyName = Regex("(?is)<friendlyName>\\s*([^<]+?)\\s*</friendlyName>")
            .find(xml)?.groupValues?.get(1)?.let(::xmlUnescape)

        var rawControlUrl: String? = null
        for (match in Regex("(?is)<service>(.*?)</service>").findAll(xml)) {
            val block = match.groupValues[1]
            if (block.contains("AVTransport", ignoreCase = true)) {
                rawControlUrl = Regex("(?is)<controlURL>\\s*([^<]+?)\\s*</controlURL>")
                    .find(block)?.groupValues?.get(1)?.trim()
                if (!rawControlUrl.isNullOrBlank()) break
            }
        }
        return friendlyName to rawControlUrl
    }

    // ---- DLNA cast (CastController.castToDlnaDevice / stop) ----

    const val AV_TRANSPORT_SERVICE = "urn:schemas-upnp-org:service:AVTransport:1"

    fun soapAction(actionName: String): String = "$AV_TRANSPORT_SERVICE#$actionName"

    /** Substring match on the whole URL, app verbatim (query included). */
    fun dlnaProtocolInfo(streamUrl: String): String = when {
        streamUrl.contains(".m3u8", ignoreCase = true) ->
            "http-get:*:application/x-mpegURL:*"
        streamUrl.contains(".mpd", ignoreCase = true) ->
            "http-get:*:application/dash+xml:*"
        else -> "http-get:*:video/mp4:*"
    }

    fun didlMetadata(streamUrl: String, title: String): String = buildString {
        append("<DIDL-Lite xmlns=\"urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/\" ")
        append("xmlns:dc=\"http://purl.org/dc/elements/1.1/\" ")
        append("xmlns:upnp=\"urn:schemas-upnp-org:metadata-1-0/upnp/\">")
        append("<item id=\"0\" parentID=\"-1\" restricted=\"1\">")
        append("<dc:title>${xmlEscape(title.ifBlank { "Tavro Stream" })}</dc:title>")
        append("<upnp:class>object.item.videoItem</upnp:class>")
        append("<res protocolInfo=\"${dlnaProtocolInfo(streamUrl)}\">${xmlEscape(streamUrl)}</res>")
        append("</item></DIDL-Lite>")
    }

    fun setAvTransportUriBody(streamUrl: String, title: String): String = """
        <?xml version="1.0" encoding="utf-8"?>
        <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
          <s:Body>
            <u:SetAVTransportURI xmlns:u="urn:schemas-upnp-org:service:AVTransport:1">
              <InstanceID>0</InstanceID>
              <CurrentURI>${xmlEscape(streamUrl)}</CurrentURI>
              <CurrentURIMetaData>${xmlEscape(didlMetadata(streamUrl, title))}</CurrentURIMetaData>
            </u:SetAVTransportURI>
          </s:Body>
        </s:Envelope>
    """.trimIndent()

    fun playBody(): String = """
        <?xml version="1.0" encoding="utf-8"?>
        <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
          <s:Body>
            <u:Play xmlns:u="urn:schemas-upnp-org:service:AVTransport:1">
              <InstanceID>0</InstanceID>
              <Speed>1</Speed>
            </u:Play>
          </s:Body>
        </s:Envelope>
    """.trimIndent()

    fun stopBody(): String = """
        <?xml version="1.0" encoding="utf-8"?>
        <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
          <s:Body>
            <u:Stop xmlns:u="urn:schemas-upnp-org:service:AVTransport:1">
              <InstanceID>0</InstanceID>
            </u:Stop>
          </s:Body>
        </s:Envelope>
    """.trimIndent()

    /**
     * TvHandoffSanitizer.isLocalOnlyUrl, host parsed by hand so common
     * code needs no java.net.URI. An unparseable host (for example an
     * underscore hostname, where URI.host is null) is NOT local, same
     * as the app.
     */
    fun isLocalOnlyUrl(url: String?): Boolean {
        val raw = url?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        val lower = raw.lowercase()
        if (lower.startsWith("file://") || lower.startsWith("content://") ||
            raw.startsWith("/")
        ) {
            return true
        }
        val host = urlHost(lower) ?: return false
        return host == "127.0.0.1" ||
            host == "localhost" ||
            host == "0.0.0.0" ||
            host == "::1" ||
            host.startsWith("127.")
    }

    private fun urlHost(lowerUrl: String): String? {
        val authorityStart = lowerUrl.indexOf("://").takeIf { it >= 0 }?.plus(3)
            ?: return null
        var authority = lowerUrl.substring(authorityStart)
            .substringBefore('/').substringBefore('?').substringBefore('#')
        if ('@' in authority) authority = authority.substringAfterLast('@')
        if (authority.startsWith("[")) {
            val close = authority.indexOf(']')
            if (close < 0) return null
            return authority.substring(1, close).trim('[', ']')
                .takeIf { it.isNotEmpty() }
        }
        val host = authority.substringBefore(':')
        if (host.isEmpty()) return null
        // URI.host rejects underscores and friends; mirror that.
        if (!host.all { it in 'a'..'z' || it in '0'..'9' || it == '.' || it == '-' }) {
            return null
        }
        return host
    }

    fun xmlEscape(value: String): String = buildString(value.length) {
        for (ch in value) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }

    // App order quirk pinned: &amp; first, so "&amp;lt;" becomes "<",
    // not "&lt;". Do not reorder without a behaviour-change decision.
    fun xmlUnescape(value: String): String = value
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")

    // ---- Streaming playback cache (StreamingPlaybackCacheManager) ----

    const val CACHE_MIN_BYTES = 64L * 1024L * 1024L
    const val CACHE_MAX_BYTES = 350L * 1024L * 1024L
    const val CACHE_DEFAULT_BYTES = 150L * 1024L * 1024L
    const val CACHE_DIR_NAME = "stream_cache"

    fun coerceCacheSizeBytes(bytes: Long): Long =
        bytes.coerceIn(CACHE_MIN_BYTES, CACHE_MAX_BYTES)

    // ---- YouTube chunked range (YoutubeChunkedDataSourceFactory) ----

    /** 10 MB chunks, app verbatim. */
    const val YOUTUBE_CHUNK_SIZE_BYTES = 10L * 1024 * 1024

    /** Host substring match, app verbatim (not a suffix check). */
    fun isYouTubeStreamHost(host: String): Boolean = host.contains("googlevideo.com")

    data class ChunkPlan(
        val chunkStart: Long,
        val chunkEnd: Long,
        val rangeValue: String,
        /** Length open() reports; -1 mirrors Media3 LENGTH_UNSET. */
        val reportedLength: Long
    )

    /**
     * remainingLength is the not-yet-read total, or -1 when unknown.
     * Note the app recomputes the end from the CURRENT start plus the
     * REMAINING length, so a known total never overshoots the stream.
     */
    fun chunkPlan(
        chunkStart: Long,
        remainingLength: Long,
        chunkSizeBytes: Long = YOUTUBE_CHUNK_SIZE_BYTES
    ): ChunkPlan {
        val end = if (remainingLength != -1L) {
            minOf(chunkStart + chunkSizeBytes - 1, chunkStart + remainingLength - 1)
        } else {
            chunkStart + chunkSizeBytes - 1
        }
        return ChunkPlan(
            chunkStart = chunkStart,
            chunkEnd = end,
            rangeValue = "$chunkStart-$end",
            reportedLength = remainingLength
        )
    }

    sealed interface ChunkAdvance {
        /** Short chunk or total exhausted: stream is done. */
        data object EndOfInput : ChunkAdvance

        /** Open the next chunk at [nextStart] with [remainingLength] left. */
        data class Next(val nextStart: Long, val remainingLength: Long) : ChunkAdvance
    }

    fun advanceChunk(
        chunkStart: Long,
        chunkEnd: Long,
        bytesReadInChunk: Long,
        remainingLength: Long
    ): ChunkAdvance {
        if (bytesReadInChunk < (chunkEnd - chunkStart + 1)) {
            return ChunkAdvance.EndOfInput
        }
        val nextStart = chunkStart + bytesReadInChunk
        if (remainingLength != -1L) {
            val remaining = remainingLength - bytesReadInChunk
            if (remaining <= 0) return ChunkAdvance.EndOfInput
            return ChunkAdvance.Next(nextStart, remaining)
        }
        return ChunkAdvance.Next(nextStart, -1L)
    }
}
