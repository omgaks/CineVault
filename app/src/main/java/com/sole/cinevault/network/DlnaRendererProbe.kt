package com.sole.cinevault.network

import java.net.HttpURLConnection
import java.net.URI
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory
import org.xml.sax.InputSource

internal fun rendererTransportProbeBody(serviceType: String): String? {
    if (!serviceType.matches(Regex("urn:schemas-upnp-org:service:AVTransport:[1-9][0-9]*"))) return null
    return """<?xml version="1.0" encoding="utf-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"><s:Body><u:GetTransportInfo xmlns:u="$serviceType"><InstanceID>0</InstanceID></u:GetTransportInfo></s:Body></s:Envelope>"""
}

internal fun parseCurrentActions(xml: String, serviceType: String): Set<String> =
    transportField(xml, serviceType, "GetCurrentTransportActionsResponse", "Actions")
        ?.split(',')?.map { it.trim() }?.filter { it == "Play" || it == "Pause" }?.toSet().orEmpty()

internal fun parseRendererTransportState(xml: String, serviceType: String): String? =
    transportField(xml, serviceType, "GetTransportInfoResponse", "CurrentTransportState")?.takeIf {
        it in setOf("STOPPED", "PLAYING", "TRANSITIONING", "PAUSED_PLAYBACK", "PAUSED_RECORDING", "RECORDING", "NO_MEDIA_PRESENT")
    }

private fun transportField(xml: String, serviceType: String, name: String, field: String): String? = runCatching {
    if (xml.length > 65536 || xml.contains("<!DOCTYPE", true) || xml.contains("<!ENTITY", true)) return null
    val builder = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
        isExpandEntityReferences = false
    }.newDocumentBuilder().apply {
        setEntityResolver { _, _ -> throw org.xml.sax.SAXException("External entities forbidden") }
    }
    val document = builder.parse(InputSource(StringReader(xml)))
    val response = document.getElementsByTagNameNS(serviceType, name)
    if (response.length != 1) return null
    val node = response.item(0) as? org.w3c.dom.Element ?: return null
    val state = node.getElementsByTagNameNS("*", field)
    if (state.length != 1) return null
    state.item(0).textContent.trim()
}.getOrNull()

internal fun probeRendererTransport(renderer: DiscoveredDlnaRenderer): String? = runCatching {
    val service = renderer.description.transport
    val url = rendererControlUrl(renderer.device.location, service.controlUrl) ?: return null
    val body = rendererTransportProbeBody(service.serviceType)?.toByteArray(Charsets.UTF_8) ?: return null
    val connection = URI(url).toURL().openConnection(java.net.Proxy.NO_PROXY) as HttpURLConnection
    try {
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 1500
        connection.readTimeout = 1500
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "text/xml; charset=utf-8")
        connection.setRequestProperty("SOAPAction", "\""+service.serviceType+"#GetTransportInfo\"")
        connection.setFixedLengthStreamingMode(body.size)
        connection.outputStream.use { it.write(body) }
        if (connection.responseCode != 200 || connection.contentLength > 65536) return null
        val output = java.io.ByteArrayOutputStream()
        val deadline = System.nanoTime() + 3_000_000_000L
        connection.inputStream.use { input ->
            val buffer = ByteArray(4096)
            while (true) {
                if (System.nanoTime() > deadline) return null
                val count = input.read(buffer)
                if (count < 0) break
                if (output.size() + count > 65536) return null
                output.write(buffer, 0, count)
            }
        }
        parseRendererTransportState(output.toString("UTF-8"), service.serviceType)
    } finally {
        connection.disconnect()
    }
}.getOrNull()
