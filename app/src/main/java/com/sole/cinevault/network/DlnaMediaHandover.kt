package com.sole.cinevault.network

import com.sole.cinevault.casting.CastReceiverMedia
import java.net.URI

private fun dlnaEscape(value: String): String = buildString {
    for (c in value) append(when (c) {
        '&' -> "&amp;"
        '<' -> "&lt;"
        '>' -> "&gt;"
        '"' -> "&quot;"
        '\'' -> "&apos;"
        else -> if (c < ' ' && c !in listOf('\t', '\n', '\r')) "" else c.toString()
    })
}

/** Contains a temporary capability URL. Never log or persist the payload. */
internal class DlnaMediaHandover(val soapAction: String, val body: String) {
    override fun toString(): String = "DlnaMediaHandover(SetAVTransportURI)"
}

internal fun prepareDlnaMediaHandover(
    serviceType: String,
    media: CastReceiverMedia,
    title: String,
): DlnaMediaHandover? {
    if (!serviceType.matches(Regex("urn:schemas-upnp-org:service:AVTransport:[1-9][0-9]*"))) return null
    val uri = runCatching { URI(media.url) }.getOrNull() ?: return null
    if (!rendererDescriptionMatchesPeer(media.url, uri.host.orEmpty()) ||
        uri.port !in 1..65535 ||
        !uri.path.matches(Regex("/cast/[A-Za-z0-9_-]{1,128}")) ||
        uri.rawQuery?.matches(Regex("token=[a-f0-9]{64}")) != true) return null
    if (!media.mimeType.matches(Regex("video/[A-Za-z0-9.+-]+"))) return null
    val name = dlnaEscape(title.take(240).ifBlank { "CineVault movie" })
    val url = dlnaEscape(media.url)
    val metadata = """<DIDL-Lite xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/"><item id="0" parentID="-1" restricted="1"><dc:title>$name</dc:title><upnp:class>object.item.videoItem.movie</upnp:class><res protocolInfo="http-get:*:${media.mimeType}:*">$url</res></item></DIDL-Lite>"""
    val body = """<?xml version="1.0" encoding="utf-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"><s:Body><u:SetAVTransportURI xmlns:u="$serviceType"><InstanceID>0</InstanceID><CurrentURI>$url</CurrentURI><CurrentURIMetaData>${dlnaEscape(metadata)}</CurrentURIMetaData></u:SetAVTransportURI></s:Body></s:Envelope>"""
    return DlnaMediaHandover("\"$serviceType#SetAVTransportURI\"", body)
}
