package com.sole.cinevault.casting

import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.Locale

/** Run off the main thread. Uses the OS route to the selected receiver, not the first Wi-Fi interface. */
fun castLocalAddress(receiver: InetAddress): Inet4Address? {
    if (receiver !is Inet4Address || receiver.isAnyLocalAddress ||
        receiver.isLoopbackAddress || receiver.isMulticastAddress) return null
    return runCatching {
        DatagramSocket().use { socket ->
            socket.connect(receiver, 9)
            val local = socket.localAddress as? Inet4Address ?: return@use null
            local.takeIf {
                !it.isAnyLocalAddress && !it.isLoopbackAddress &&
                    NetworkInterface.getByInetAddress(it)?.isUp == true
            }
        }
    }.getOrNull()
}

/** Contains a capability URL; do not log or persist. */
class CastReceiverMedia(val url: String, val mimeType: String) {
    override fun toString(): String = "CastReceiverMedia(mimeType=$mimeType)"
}

fun castMediaMimeType(filename: String): String? =
    when (filename.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
        "mp4", "m4v" -> "video/mp4"
        "webm" -> "video/webm"
        "mkv" -> "video/x-matroska"
        "mov" -> "video/quicktime"
        "avi" -> "video/x-msvideo"
        "ts", "m2ts" -> "video/mp2t"
        else -> null
    }

fun prepareCastReceiverMedia(
    localAddress: Inet4Address,
    port: Int,
    token: String,
    mediaId: String,
    filename: String,
): CastReceiverMedia? {
    if (localAddress.isAnyLocalAddress || localAddress.isLoopbackAddress ||
        localAddress.isMulticastAddress || port !in 1..65535 ||
        !token.matches(Regex("[a-f0-9]{64}")) ||
        !mediaId.matches(Regex("[A-Za-z0-9_-]{1,128}"))) return null
    val mime = castMediaMimeType(filename) ?: return null
    return CastReceiverMedia("http://${localAddress.hostAddress}:$port/cast/$mediaId?token=$token", mime)
}
