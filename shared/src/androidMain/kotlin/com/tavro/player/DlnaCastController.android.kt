// Expert EJ round33 cast lane (sascio): app CastController actual.
// Instance owned by the caller, NOT the app object singleton; decisions
// come from CastCachePolicy. Unwired, compile/device UNVERIFIED.
package com.tavro.player

import android.content.Context
import android.net.wifi.WifiManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URI
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * DLNA/UPnP discovery and AVTransport control, app behaviour verbatim.
 * [httpClient] is caller-resolved; the default keeps the app timeouts
 * (connect 3s, read/write 4s) on a plain client with no app DNS or
 * interceptors, exactly like the app controller built for itself.
 */
class DlnaCastController(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .writeTimeout(4, TimeUnit.SECONDS)
        .build()
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val scanGuard = AtomicBoolean(false)
    private val soapMediaType = "text/xml; charset=\"utf-8\"".toMediaType()

    private val _discoveredDevices = MutableStateFlow<List<DlnaCastDevice>>(emptyList())
    val discoveredDevices: StateFlow<List<DlnaCastDevice>> =
        _discoveredDevices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _scanError = MutableStateFlow<String?>(null)
    val scanError: StateFlow<String?> = _scanError.asStateFlow()

    private val _activeCastDevice = MutableStateFlow<DlnaCastDevice?>(null)
    val activeCastDevice: StateFlow<DlnaCastDevice?> = _activeCastDevice.asStateFlow()

    /**
     * Scans the local Wi-Fi network using SSDP (UPnP / DLNA discovery).
     * Multicast lock acquisition is guarded against missing permissions
     * or OEM restrictions, as in the app. A second concurrent scan is
     * dropped by the guard, also as in the app.
     */
    suspend fun scanDevices(context: Context) = withContext(Dispatchers.IO) {
        if (!scanGuard.compareAndSet(false, true)) return@withContext
        _isScanning.value = true
        _scanError.value = null

        var multicastLock: WifiManager.MulticastLock? = null
        try {
            val wifiManager = context.applicationContext
                .getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock = wifiManager?.createMulticastLock("TAVROCastLock")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (_: SecurityException) {
            multicastLock = null
        } catch (_: Exception) {
            multicastLock = null
        }

        var found: List<DlnaCastDevice> = emptyList()

        try {
            val group = InetAddress.getByName(CastCachePolicy.SSDP_GROUP)
            DatagramSocket().use { socket ->
                socket.broadcast = true
                socket.soTimeout = CastCachePolicy.SSDP_SOCKET_TIMEOUT_MS

                for (st in CastCachePolicy.SSDP_SEARCH_TARGETS) {
                    val bytes = CastCachePolicy.ssdpSearchQuery(st)
                        .toByteArray(Charsets.UTF_8)
                    socket.send(
                        DatagramPacket(
                            bytes, bytes.size, group, CastCachePolicy.SSDP_PORT
                        )
                    )
                }

                val buffer = ByteArray(CastCachePolicy.SSDP_BUFFER_BYTES)
                val startTime = System.currentTimeMillis()

                while (System.currentTimeMillis() - startTime <
                    CastCachePolicy.SSDP_SCAN_WINDOW_MS
                ) {
                    try {
                        val receivePacket = DatagramPacket(buffer, buffer.size)
                        socket.receive(receivePacket)
                        val response = String(
                            receivePacket.data, 0, receivePacket.length,
                            Charsets.UTF_8
                        )
                        val ip = receivePacket.address?.hostAddress.orEmpty()
                        if (ip.isBlank()) continue

                        val location = CastCachePolicy.ssdpLocation(response, ip)
                        val serverName = CastCachePolicy.ssdpServerName(response, ip)
                        if (CastCachePolicy.ssdpAlreadySeen(found, ip, location)) {
                            continue
                        }

                        val (friendlyName, controlUrl) =
                            fetchUpnpDescription(location)
                        val device = CastCachePolicy.discoveredDevice(
                            ip = ip,
                            location = location,
                            friendlyName = friendlyName,
                            serverName = serverName,
                            controlUrl = controlUrl
                        )
                        val merged = CastCachePolicy.mergeDiscovered(found, device)
                        if (merged !== found) {
                            found = merged
                            _discoveredDevices.value = found
                        }
                    } catch (_: SocketTimeoutException) {
                        break
                    } catch (_: Exception) {
                    }
                }
            }
        } catch (e: Exception) {
            _scanError.value = e.message ?: "Unable to scan local Wi-Fi network"
        } finally {
            try {
                if (multicastLock?.isHeld == true) {
                    multicastLock.release()
                }
            } catch (_: Exception) {
            }
            _isScanning.value = false
            scanGuard.set(false)
        }
    }

    private fun fetchUpnpDescription(locationUrl: String): Pair<String?, String?> {
        if (!CastCachePolicy.isHttpLocation(locationUrl)) return null to null
        return try {
            val req = Request.Builder().url(locationUrl).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null to null
                val xml = resp.body?.string().orEmpty()
                val (friendlyName, rawControlUrl) =
                    CastCachePolicy.parseUpnpDescription(xml)
                val resolvedControlUrl = rawControlUrl?.let { raw ->
                    runCatching {
                        URI(locationUrl)
                            .resolve(CastCachePolicy.xmlUnescape(raw)).toString()
                    }.getOrNull()
                }
                friendlyName to resolvedControlUrl
            }
        } catch (_: Exception) {
            null to null
        }
    }

    /** Sends a stream URL to a DLNA AVTransport renderer and plays it. */
    suspend fun castToDlnaDevice(
        device: DlnaCastDevice,
        streamUrl: String,
        title: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (streamUrl.isBlank()) {
            return@withContext Result.failure(
                IllegalArgumentException("Video source is not loaded yet")
            )
        }
        if (CastCachePolicy.isLocalOnlyUrl(streamUrl)) {
            return@withContext Result.failure(
                IllegalStateException(
                    "Local proxy stream cannot be cast over DLNA — use TAVRO TV instead"
                )
            )
        }

        val controlUrl = device.controlUrl?.takeIf { it.isNotBlank() }
            ?: fetchUpnpDescription(device.location).second
            ?: return@withContext Result.failure(
                IOException(
                    "${device.name} did not expose a DLNA playback control endpoint"
                )
            )

        val setRes = postSoapAction(
            controlUrl = controlUrl,
            action = CastCachePolicy.soapAction("SetAVTransportURI"),
            bodyXml = CastCachePolicy.setAvTransportUriBody(streamUrl, title)
        )
        if (setRes.isFailure) return@withContext setRes

        val playRes = postSoapAction(
            controlUrl = controlUrl,
            action = CastCachePolicy.soapAction("Play"),
            bodyXml = CastCachePolicy.playBody()
        )
        if (playRes.isSuccess) {
            _activeCastDevice.value =
                if (device.controlUrl == null) device.copy(controlUrl = controlUrl)
                else device
        }
        playRes
    }

    suspend fun stopDlnaPlayback(device: DlnaCastDevice) =
        withContext(Dispatchers.IO) {
            val controlUrl = device.controlUrl?.takeIf { it.isNotBlank() }
                ?: return@withContext
            runCatching {
                postSoapAction(
                    controlUrl = controlUrl,
                    action = CastCachePolicy.soapAction("Stop"),
                    bodyXml = CastCachePolicy.stopBody()
                )
            }
        }

    private fun postSoapAction(
        controlUrl: String,
        action: String,
        bodyXml: String
    ): Result<Unit> {
        return try {
            val req = Request.Builder()
                .url(controlUrl)
                .header("Content-Type", "text/xml; charset=\"utf-8\"")
                .header("SOAPACTION", "\"$action\"")
                .post(bodyXml.toRequestBody(soapMediaType))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    Result.success(Unit)
                } else {
                    Result.failure(IOException("TV renderer returned HTTP ${resp.code}"))
                }
            }
        } catch (e: Exception) {
            Result.failure(IOException(e.message ?: "Failed to reach DLNA renderer", e))
        }
    }

    fun selectDevice(device: DlnaCastDevice?) {
        _activeCastDevice.value = device
    }

    fun disconnect() {
        val prev = _activeCastDevice.value
        _activeCastDevice.value = null
        if (prev != null && !prev.controlUrl.isNullOrBlank()) {
            scope.launch {
                stopDlnaPlayback(prev)
            }
        }
    }
}
