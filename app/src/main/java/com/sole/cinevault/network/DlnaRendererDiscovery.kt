package com.sole.cinevault.network

import java.net.URI
import java.net.HttpURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal fun rendererDescriptionMatchesPeer(location: String, peer: String): Boolean = runCatching {
    val uri = URI(location)
    val octets = peer.split('.').map { it.toIntOrNull() ?: -1 }
    uri.scheme.equals("http", true) && uri.host == peer &&
        octets.size == 4 && octets.all { it in 0..255 } &&
        octets[0] in 1..223 && octets[0] != 127 &&
        uri.userInfo == null && uri.fragment == null &&
        (uri.port == -1 || uri.port in 1..65535)
}.getOrDefault(false)

internal data class DiscoveredDlnaRenderer(
    val device: DlnaDevice,
    val description: DlnaRendererDescription,
    val transportState: String? = null,
)

internal class DlnaRendererDiscovery(private val ssdp: SsdpDiscovery = SsdpDiscovery()) {
    suspend fun discover(): List<DiscoveredDlnaRenderer> = withContext(Dispatchers.IO) {
        val found = linkedMapOf<String, DiscoveredDlnaRenderer>()
        for (device in ssdp.discoverMediaRenderers().take(16)) {
            coroutineContext.ensureActive()
            val key = device.usn.substringBefore("::").lowercase()
            if (key in found) continue
            val description = load(device.location) ?: continue
            val renderer = DiscoveredDlnaRenderer(device, description)
            coroutineContext.ensureActive()
            found[key] = renderer.copy(transportState = probeRendererTransport(renderer))
        }
        found.values.toList()
    }

    private fun load(location: String): DlnaRendererDescription? = runCatching {
        val uri = URI(location)
        if (!rendererDescriptionMatchesPeer(location, uri.host.orEmpty())) return null
        val connection = uri.toURL().openConnection(java.net.Proxy.NO_PROXY) as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 1500
            connection.readTimeout = 1500
            if (connection.responseCode != 200) return null
            val limit = 512 * 1024
            if (connection.contentLength > limit) return null
            val bytes = connection.inputStream.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                val deadline = System.nanoTime() + 3_000_000_000L
                while (true) {
                    if (System.nanoTime() > deadline) return null
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (output.size() + count > limit) return null
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            parseRendererDescription(bytes.toString(Charsets.UTF_8), location)
        } finally {
            connection.disconnect()
        }
    }.getOrNull()
}
