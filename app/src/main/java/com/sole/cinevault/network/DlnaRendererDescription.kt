package com.sole.cinevault.network

import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import java.net.URI

internal data class DlnaRendererDescription(
    val friendlyName: String,
    val manufacturer: String?,
    val model: String?,
    val transport: DlnaService,
    val renderingControl: DlnaService?,
)

internal fun rendererControlUrl(location: String, control: String): String? = runCatching {
    val base = URI(location)
    if (control.isBlank()) return null
    val target = base.resolve(control.trim())
    fun port(uri: URI) = if (uri.port != -1) uri.port else if (uri.scheme.equals("https", true)) 443 else 80
    target.toString().takeIf {
        base.scheme?.lowercase() in setOf("http", "https") &&
            base.host != null && target.host.equals(base.host, true) &&
            target.scheme.equals(base.scheme, true) && port(target) == port(base) &&
            base.userInfo == null && target.userInfo == null && target.fragment == null &&
            isSafeHttpUrl(it)
    }
}.getOrNull()

internal fun parseRendererDescription(xml: String, location: String): DlnaRendererDescription? = runCatching {
    if (xml.length > 512 * 1024 || xml.contains("<!DOCTYPE", true) || xml.contains("<!ENTITY", true)) return null
    val factory = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
        isExpandEntityReferences = false
    }
    val builder = factory.newDocumentBuilder().apply {
        setEntityResolver { _, _ -> throw org.xml.sax.SAXException("External entities are not allowed") }
    }
    val root = builder.parse(InputSource(StringReader(xml))).documentElement
    fun Element.children(tag: String): List<Element> =
        (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }
            .filter { (it.localName ?: it.tagName.substringAfter(':')) == tag }
    fun Element.value(tag: String): String? = children(tag).firstOrNull()?.textContent?.trim()
    val devices = root.getElementsByTagNameNS("*", "device")
    for (index in 0 until devices.length) {
        val device = devices.item(index) as? Element ?: continue
        if (device.value("deviceType")?.matches(Regex("urn:schemas-upnp-org:device:MediaRenderer:[1-9][0-9]*")) != true) continue
        val services = device.children("serviceList").flatMap { it.children("service") }.mapNotNull {
            val type = it.value("serviceType") ?: return@mapNotNull null
            val url = it.value("controlURL")?.let { control -> rendererControlUrl(location, control) } ?: return@mapNotNull null
            DlnaService(type, url)
        }
        fun service(name: String) = services.firstOrNull {
            it.serviceType.matches(Regex("urn:schemas-upnp-org:service:$name:[1-9][0-9]*"))
        }
        val transport = service("AVTransport") ?: continue
        return DlnaRendererDescription(
            device.value("friendlyName")?.take(120)?.takeIf { it.isNotBlank() } ?: "DLNA Renderer",
            device.value("manufacturer")?.take(120),
            device.value("modelName")?.take(120),
            transport,
            service("RenderingControl"),
        )
    }
    null
}.getOrNull()
