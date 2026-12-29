package com.sole.cinevault.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.ensureActive
import java.net.NetworkInterface
import java.net.MulticastSocket
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

class SsdpDiscovery(
    private val timeoutMs: Int = 2_500,
) {
    suspend fun discoverMediaServers(): List<DlnaDevice> = discover(SSDP_MEDIA_SERVER)

    // Tethering may leave the default route on cellular. Also search the local AP interface,
    // without broadcasting the device catalogue or changing the process network binding.
    suspend fun discoverMediaRenderers(): List<DlnaDevice> = withContext(Dispatchers.IO) {
        val accessPoints = try {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().filter { nic ->
                isHotspotInterface(nic.name) && nic.isUp && !nic.isLoopback &&
                    nic.inetAddresses.toList().any { it is java.net.Inet4Address && it.isSiteLocalAddress }
            }.take(2)
        } catch (_: java.net.SocketException) {
            emptyList()
        }
        (listOf<NetworkInterface?>(null) + accessPoints).map { nic ->
            async {
                try { discover(SSDP_MEDIA_RENDERER, nic) }
                catch (_: java.io.IOException) { emptyList() }
                catch (_: SecurityException) { emptyList() }
            }
        }.awaitAll().flatten().distinctBy { it.usn }
    }

    private suspend fun discover(target: String, nic: NetworkInterface? = null): List<DlnaDevice> = withContext(Dispatchers.IO) {
        val request = buildSsdpSearch(target).toByteArray(Charsets.US_ASCII)
        val found = linkedMapOf<String, DlnaDevice>()

        val sender = if (nic == null) DatagramSocket() else MulticastSocket()
        sender.use { socket ->
            if (socket is MulticastSocket && nic != null) {
                socket.networkInterface = nic
                socket.timeToLive = 1
            }
            socket.soTimeout = timeoutMs
            socket.send(
                DatagramPacket(
                    request,
                    request.size,
                    InetAddress.getByName("239.255.255.250"),
                    1900,
                )
            )

            val start = System.nanoTime()
            val buffer = ByteArray(16 * 1024)
            while (found.size < 64) {
                coroutineContext.ensureActive()
                val remaining = timeoutMs - (System.nanoTime() - start) / 1_000_000L
                if (remaining <= 0L) break
                socket.soTimeout = minOf(remaining, 250L).toInt()
                val packet = DatagramPacket(buffer, buffer.size)
                try {
                    socket.receive(packet)
                    val response = String(packet.data, packet.offset, packet.length, Charsets.ISO_8859_1)
                    parseSsdpResponse(response, expectedTarget = if (target == SSDP_MEDIA_RENDERER) target else null)?.let { device ->
                        if (target != SSDP_MEDIA_RENDERER || rendererDescriptionMatchesPeer(device.location, packet.address.hostAddress.orEmpty())) {
                            found[device.usn] = device
                        }
                    }
                } catch (_: java.net.SocketTimeoutException) {
                    // Poll for cancellation without shortening the discovery window.
                    continue
                }
            }
        }
        found.values.toList()
    }
}

internal const val SSDP_MEDIA_SERVER = "urn:schemas-upnp-org:device:MediaServer:1"
internal const val SSDP_MEDIA_RENDERER = "urn:schemas-upnp-org:device:MediaRenderer:1"

internal fun buildSsdpSearch(target: String = SSDP_MEDIA_SERVER): String =
    "M-SEARCH * HTTP/1.1\r\n" +
        "HOST: 239.255.255.250:1900\r\n" +
        "MAN: \"ssdp:discover\"\r\n" +
        "MX: 2\r\n" +
        "ST: $target\r\n\r\n"

internal fun parseSsdpResponse(response: String, expectedTarget: String? = null): DlnaDevice? {
    val lines = response.split("\r\n", "\n")
    if (lines.firstOrNull()?.contains("200 OK", ignoreCase = true) != true) return null
    val headers = lines.drop(1).mapNotNull { line ->
        val colon = line.indexOf(':')
        if (colon <= 0) null
        else line.substring(0, colon).trim().lowercase() to line.substring(colon + 1).trim()
    }.toMap()

    if (expectedTarget != null && !expectedTarget.equals(headers["st"], ignoreCase = true)) return null
    val location = headers["location"]?.takeIf(::isSafeHttpUrl) ?: return null
    val usn = headers["usn"]?.takeIf(String::isNotBlank) ?: return null
    return DlnaDevice(usn = usn, location = location, server = headers["server"])
}


internal fun isHotspotInterface(name: String): Boolean =
    name.matches(Regex("(?:ap|wlan|swlan|softap)[0-9]{1,2}"))
