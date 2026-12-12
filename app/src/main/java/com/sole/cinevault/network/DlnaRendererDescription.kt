package com.sole.cinevault.network

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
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
    val parser = XmlPullParserFactory.newInstance().newPullParser().apply {
        setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        setInput(StringReader(xml))
    }
    data class Device(
        var type: String = "",
        var name: String = "",
        var manufacturer: String? = null,
        var model: String? = null,
        val services: MutableList<DlnaService> = mutableListOf(),
    )
    val devices = mutableListOf<Device>()
    val stack = mutableListOf<Device>()
    var serviceType: String? = null
    var control: String? = null
    var serviceDepth = -1
    while (parser.eventType != XmlPullParser.END_DOCUMENT) {
        val tag = parser.name?.substringAfter(':')
        when (parser.eventType) {
            XmlPullParser.START_TAG -> when (tag) {
                "device" -> Device().also { stack.add(it); devices.add(it) }
                "deviceType" -> stack.lastOrNull()?.let { it.type = parser.nextText().trim() }
                "friendlyName" -> stack.lastOrNull()?.let { it.name = parser.nextText().trim().take(120) }
                "manufacturer" -> stack.lastOrNull()?.let { it.manufacturer = parser.nextText().trim().take(120) }
                "modelName" -> stack.lastOrNull()?.let { it.model = parser.nextText().trim().take(120) }
                "service" -> { serviceDepth = parser.depth; serviceType = null; control = null }
                "serviceType" -> if (serviceDepth >= 0) serviceType = parser.nextText().trim()
                "controlURL" -> if (serviceDepth >= 0) control = parser.nextText().trim()
            }
            XmlPullParser.END_TAG -> when (tag) {
                "service" -> if (parser.depth == serviceDepth) {
                    val type = serviceType
                    val url = control?.let { rendererControlUrl(location, it) }
                    if (type != null && url != null) stack.lastOrNull()?.services?.add(DlnaService(type, url))
                    serviceDepth = -1
                }
                "device" -> if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
            }
        }
        parser.next()
    }
    val renderer = devices.firstOrNull { it.type.matches(Regex("urn:schemas-upnp-org:device:MediaRenderer:[1-9][0-9]*")) } ?: return null
    fun service(name: String) = renderer.services.firstOrNull {
        it.serviceType.matches(Regex("urn:schemas-upnp-org:service:$name:[1-9][0-9]*"))
    }
    DlnaRendererDescription(renderer.name.ifBlank { "DLNA Renderer" }, renderer.manufacturer, renderer.model,
        service("AVTransport") ?: return null, service("RenderingControl"))
}.getOrNull()
