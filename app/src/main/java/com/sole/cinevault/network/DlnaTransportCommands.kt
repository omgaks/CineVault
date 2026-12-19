package com.sole.cinevault.network

import com.sole.cinevault.casting.CastReceiverMedia
import java.net.URI
import java.net.HttpURLConnection
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory
import org.xml.sax.InputSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class DlnaCommandResult { ACCEPTED, REJECTED, UNREACHABLE, INVALID_RESPONSE }

internal fun validateDlnaCommandResponse(xml: String, service: String, action: String): Boolean = runCatching {
    if (xml.length > 65536 || xml.contains("<!DOCTYPE", true) || xml.contains("<!ENTITY", true)) return false
    val builder = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
        isExpandEntityReferences = false
    }.newDocumentBuilder().apply {
        setEntityResolver { _, _ -> throw org.xml.sax.SAXException("External entities forbidden") }
    }
    val doc = builder.parse(InputSource(StringReader(xml)))
    val ns = "http://schemas.xmlsoap.org/soap/envelope/"
    val root = doc.documentElement
    if (root.namespaceURI != ns || root.localName != "Envelope") return false
    val body = root.getElementsByTagNameNS(ns, "Body")
    if (body.length != 1 || body.item(0).parentNode != root) return false
    val elements = body.item(0).childNodes
    val children = (0 until elements.length).mapNotNull { elements.item(it) as? org.w3c.dom.Element }
    children.size == 1 && children[0].namespaceURI == service && children[0].localName == action + "Response"
}.getOrDefault(false)

internal data class DlnaPositionInfo(val positionMs: Long, val durationMs: Long?, val trackUri: String) {
    override fun toString() = "DlnaPositionInfo(positionMs=$positionMs, durationMs=$durationMs, trackUri=<redacted>)"
}

internal fun parseDlnaTimeMs(value: String): Long? {
    val match = Regex("([0-9]{1,9}):([0-5][0-9]):([0-5][0-9])(?:\\.([0-9]{1,3}))?").matchEntire(value.trim()) ?: return null
    val (hours, minutes, seconds, fraction) = match.destructured
    return (hours.toLong() * 3600 + minutes.toLong() * 60 + seconds.toLong()) * 1000 +
        fraction.padEnd(3, '0').toLong()
}

/** REL_TIME uses whole seconds for compatibility with legacy renderers. */
internal fun formatDlnaSeekTime(positionMs: Long): String? {
    if (positionMs < 0L) return null
    val seconds = positionMs / 1000L
    val hours = seconds / 3600L
    if (hours > 999999999L) return null
    return java.lang.String.format(java.util.Locale.ROOT, "%02d:%02d:%02d",
        hours, (seconds / 60L) % 60L, seconds % 60L)
}

internal fun parseDlnaPositionInfo(xml: String, service: String): DlnaPositionInfo? = runCatching {
    if (!validateDlnaCommandResponse(xml, service, "GetPositionInfo")) return null
    val builder = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
        isExpandEntityReferences = false
    }.newDocumentBuilder().apply {
        setEntityResolver { _, _ -> throw org.xml.sax.SAXException("External entities forbidden") }
    }
    val doc = builder.parse(InputSource(StringReader(xml)))
    val response = doc.getElementsByTagNameNS(service, "GetPositionInfoResponse").item(0) ?: return null
    fun field(name: String): String? {
        val nodes = response.childNodes
        val matches = (0 until nodes.length).mapNotNull { nodes.item(it) as? org.w3c.dom.Element }
            .filter { it.localName == name && (it.namespaceURI.isNullOrEmpty() || it.namespaceURI == service) }
        return matches.singleOrNull()?.textContent?.trim()
    }
    val uri = field("TrackURI")?.takeIf { it.isNotBlank() && it.length <= 4096 && it != "NOT_IMPLEMENTED" } ?: return null
    val position = parseDlnaTimeMs(field("RelTime") ?: return null) ?: return null
    val duration = field("TrackDuration")?.let(::parseDlnaTimeMs)?.takeIf { it > 0 }
    DlnaPositionInfo(if (duration != null) position.coerceAtMost(duration) else position, duration, uri)
}.getOrNull()

internal class DlnaTransportCommands(private val renderer: DiscoveredDlnaRenderer) : RenderingControl {
    suspend fun setMedia(media: CastReceiverMedia, title: String): DlnaCommandResult {
        val payload = prepareDlnaMediaHandover(renderer.description.transport.serviceType, media, title)
            ?: return DlnaCommandResult.REJECTED
        return execute("SetAVTransportURI", payload.body)
    }

    suspend fun play() = simple("Play", "<Speed>1</Speed>")
    suspend fun pause() = simple("Pause", "")
    suspend fun stop() = simple("Stop", "")

    suspend fun seek(positionMs: Long): DlnaCommandResult {
        val target = formatDlnaSeekTime(positionMs) ?: return DlnaCommandResult.REJECTED
        return simple("Seek", "<Unit>REL_TIME</Unit><Target>$target</Target>")
    }

    private suspend fun simple(action: String, args: String): DlnaCommandResult {
        val service = renderer.description.transport.serviceType
        if (!service.matches(Regex("urn:schemas-upnp-org:service:AVTransport:[1-9][0-9]*"))) return DlnaCommandResult.REJECTED
        val body = """<?xml version="1.0" encoding="utf-8"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"><s:Body><u:$action xmlns:u="$service"><InstanceID>0</InstanceID>$args</u:$action></s:Body></s:Envelope>"""
        return execute(action, body)
    }

    suspend fun supportedActions(): Set<String> {
        val service = renderer.description.transport.serviceType
        val body = rendererTransportProbeBody(service)?.replace("GetTransportInfo", "GetCurrentTransportActions")
            ?: return emptySet()
        var actions = emptySet<String>()
        val result = execute("GetCurrentTransportActions", body) {
            actions = parseCurrentActions(it, service)
            actions.isNotEmpty()
        }
        return if (result == DlnaCommandResult.ACCEPTED) actions else emptySet()
    }

    suspend fun currentUri(): String? {
        val service = renderer.description.transport.serviceType
        if (!service.matches(Regex("urn:schemas-upnp-org:service:AVTransport:[1-9][0-9]*"))) return null
        val body = """<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"><s:Body><u:GetMediaInfo xmlns:u="$service"><InstanceID>0</InstanceID></u:GetMediaInfo></s:Body></s:Envelope>"""
        var uri: String? = null
        val result = execute("GetMediaInfo", body) { xml ->
            uri = parseDlnaCurrentUri(xml, service)
            uri != null
        }
        return if (result == DlnaCommandResult.ACCEPTED) uri else null
    }

    suspend fun positionInfo(): DlnaPositionInfo? {
        val service = renderer.description.transport.serviceType
        if (!service.matches(Regex("urn:schemas-upnp-org:service:AVTransport:[1-9][0-9]*"))) return null
        val body = """<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"><s:Body><u:GetPositionInfo xmlns:u="$service"><InstanceID>0</InstanceID></u:GetPositionInfo></s:Body></s:Envelope>"""
        var info: DlnaPositionInfo? = null
        val result = execute("GetPositionInfo", body) { xml ->
            info = parseDlnaPositionInfo(xml, service)
            info != null
        }
        return if (result == DlnaCommandResult.ACCEPTED) info else null
    }

    val hasRenderingControl: Boolean
        get() = renderingService() != null

    private fun renderingService(): DlnaService? =
        renderer.description.renderingControl?.takeIf {
            it.serviceType.matches(Regex("urn:schemas-upnp-org:service:RenderingControl:[1-9][0-9]*")) &&
                rendererControlUrl(renderer.device.location, it.controlUrl) != null
        }

    override suspend fun volume(): Int? {
        val service = renderingService() ?: return null
        val action = "GetVolume"
        val body = """<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"><s:Body><u:GetVolume xmlns:u="${service.serviceType}"><InstanceID>0</InstanceID><Channel>Master</Channel></u:GetVolume></s:Body></s:Envelope>"""
        var volume: Int? = null
        val result = execute(action, body, service) { xml ->
            volume = parseDlnaVolume(xml, service.serviceType)
            volume != null
        }
        return if (result == DlnaCommandResult.ACCEPTED) volume else null
    }

    override suspend fun setVolume(volume: Int): DlnaCommandResult {
        if (volume !in 0..100) return DlnaCommandResult.REJECTED
        return renderingCommand("SetVolume", "<DesiredVolume>$volume</DesiredVolume>")
    }

    override suspend fun setMute(muted: Boolean): DlnaCommandResult =
        renderingCommand("SetMute", "<DesiredMute>${if (muted) 1 else 0}</DesiredMute>")

    override suspend fun muted(): Boolean? {
        val service = renderingService() ?: return null
        var muted: Boolean? = null
        val result = renderingCommand("GetMute", "") { xml ->
            muted = parseDlnaMute(xml, service.serviceType)
            muted != null
        }
        return if (result == DlnaCommandResult.ACCEPTED) muted else null
    }

    private suspend fun renderingCommand(action: String, args: String,
        validate: ((String) -> Boolean)? = null,
    ): DlnaCommandResult {
        val service = renderingService() ?: return DlnaCommandResult.REJECTED
        val body = """<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"><s:Body><u:$action xmlns:u="${service.serviceType}"><InstanceID>0</InstanceID><Channel>Master</Channel>$args</u:$action></s:Body></s:Envelope>"""
        return execute(action, body, service, validate)
    }

    private suspend fun execute(action: String, body: String,
        service: DlnaService = renderer.description.transport,
        validate: ((String) -> Boolean)? = null,
    ): DlnaCommandResult = withContext(Dispatchers.IO) {
        val location = renderer.device.location
        val host = runCatching { URI(location).host }.getOrNull() ?: return@withContext DlnaCommandResult.REJECTED
        if (!rendererDescriptionMatchesPeer(location, host)) return@withContext DlnaCommandResult.REJECTED
        val url = rendererControlUrl(location, service.controlUrl) ?: return@withContext DlnaCommandResult.REJECTED
        try {
            val connection = URI(url).toURL().openConnection(java.net.Proxy.NO_PROXY) as HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 2000
                connection.readTimeout = 2000
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "text/xml; charset=utf-8")
                connection.setRequestProperty("SOAPAction", "\""+service.serviceType+"#"+action+"\"")
                val bytes = body.toByteArray(Charsets.UTF_8)
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.outputStream.use { it.write(bytes) }
                if (connection.responseCode != 200) return@withContext DlnaCommandResult.REJECTED
                if (connection.contentLength > 65536) return@withContext DlnaCommandResult.INVALID_RESPONSE
                val output = java.io.ByteArrayOutputStream()
                val deadline = System.nanoTime() + 3_000_000_000L
                connection.inputStream.use { input ->
                    val buffer = ByteArray(4096)
                    while (true) {
                        if (System.nanoTime() > deadline) return@withContext DlnaCommandResult.INVALID_RESPONSE
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (output.size() + count > 65536) return@withContext DlnaCommandResult.INVALID_RESPONSE
                        output.write(buffer, 0, count)
                    }
                }
                val xml = output.toString("UTF-8")
                if (validateDlnaCommandResponse(xml, service.serviceType, action) && (validate?.invoke(xml) ?: true))
                    DlnaCommandResult.ACCEPTED else DlnaCommandResult.INVALID_RESPONSE
            } finally { connection.disconnect() }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            DlnaCommandResult.UNREACHABLE
        }
    }
}

internal fun parseDlnaVolume(xml: String, service: String): Int? = runCatching {
    if (!validateDlnaCommandResponse(xml, service, "GetVolume")) return null
    val builder = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
        isExpandEntityReferences = false
    }.newDocumentBuilder().apply {
        setEntityResolver { _, _ -> throw org.xml.sax.SAXException("External entities forbidden") }
    }
    val doc = builder.parse(InputSource(StringReader(xml)))
    val body = doc.documentElement.getElementsByTagNameNS("http://schemas.xmlsoap.org/soap/envelope/", "Body").item(0)
        ?: return null
    val response = (0 until body.childNodes.length).mapNotNull { body.childNodes.item(it) as? org.w3c.dom.Element }.singleOrNull() ?: return null
    val fields = (0 until response.childNodes.length).mapNotNull { response.childNodes.item(it) as? org.w3c.dom.Element }
        .filter { it.localName == "CurrentVolume" && (it.namespaceURI.isNullOrEmpty() || it.namespaceURI == service) }
    fields.singleOrNull()?.textContent?.trim()?.toIntOrNull()?.takeIf { it in 0..100 }
}.getOrNull()

internal fun parseDlnaMute(xml: String, service: String): Boolean? = runCatching {
    if (!validateDlnaCommandResponse(xml, service, "GetMute")) return null
    val builder = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
        isExpandEntityReferences = false
    }.newDocumentBuilder().apply {
        setEntityResolver { _, _ -> throw org.xml.sax.SAXException("External entities forbidden") }
    }
    val doc = builder.parse(InputSource(StringReader(xml)))
    val body = doc.documentElement.getElementsByTagNameNS("http://schemas.xmlsoap.org/soap/envelope/", "Body").item(0)
        ?: return null
    val response = (0 until body.childNodes.length).mapNotNull { body.childNodes.item(it) as? org.w3c.dom.Element }.singleOrNull() ?: return null
    val fields = (0 until response.childNodes.length).mapNotNull { response.childNodes.item(it) as? org.w3c.dom.Element }
        .filter { it.localName == "CurrentMute" && (it.namespaceURI.isNullOrEmpty() || it.namespaceURI == service) }
    when (fields.singleOrNull()?.textContent?.trim()?.lowercase(java.util.Locale.ROOT)) {
        "1", "true" -> true
        "0", "false" -> false
        else -> null
    }
}.getOrNull()
