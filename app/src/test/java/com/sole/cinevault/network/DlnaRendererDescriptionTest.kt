package com.sole.cinevault.network

import org.junit.Assert.*
import org.junit.Test

class DlnaRendererDescriptionTest {
    private val location = "http://192.168.1.20:8200/root.xml"
    private fun description(control: String = "/transport", type: String = "MediaRenderer") = """
        <root><device>
        <deviceType>urn:schemas-upnp-org:device:$type:1</deviceType>
        <friendlyName>Living Room TV</friendlyName><manufacturer>Example</manufacturer><modelName>TV1</modelName>
        <serviceList><service><serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType>
        <controlURL>$control</controlURL></service>
        <service><serviceType>urn:schemas-upnp-org:service:RenderingControl:1</serviceType>
        <controlURL>/volume</controlURL></service></serviceList>
        </device></root>
    """.trimIndent()

    @Test fun identifiesRendererAndControls() {
        val renderer = parseRendererDescription(description(), location)!!
        assertEquals("Living Room TV", renderer.friendlyName)
        assertEquals("Example", renderer.manufacturer)
        assertEquals("TV1", renderer.model)
        assertEquals("http://192.168.1.20:8200/transport", renderer.transport.controlUrl)
        assertNotNull(renderer.renderingControl)
    }

    @Test fun rejectsUnrelatedDevicesAndUnsafeEndpoints() {
        assertNull(parseRendererDescription(description(type = "MediaServer"), location))
        assertNull(parseRendererDescription(description("http://192.168.1.21:8200/transport"), location))
        assertNull(rendererControlUrl(location, "http://192.168.1.20:9000/transport"))
        assertNull(rendererControlUrl(location, "http://user@192.168.1.20:8200/transport"))
        assertNull(parseRendererDescription("<!DOCTYPE root>" + description(), location))
    }
}
