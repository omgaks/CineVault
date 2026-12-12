package com.sole.cinevault.network

import org.junit.Assert.*
import org.junit.Test

class DlnaRendererProbeTest {
    private val service = "urn:schemas-upnp-org:service:AVTransport:1"

    @Test fun peerMustMatchDescriptionEndpoint() {
        assertTrue(rendererDescriptionMatchesPeer("http://192.168.1.20:8200/root.xml", "192.168.1.20"))
        assertFalse(rendererDescriptionMatchesPeer("http://192.168.1.21/root.xml", "192.168.1.20"))
        assertFalse(rendererDescriptionMatchesPeer("http://127.0.0.1/root.xml", "127.0.0.1"))
        assertFalse(rendererDescriptionMatchesPeer("http://user@192.168.1.20/root.xml", "192.168.1.20"))
        assertFalse(rendererDescriptionMatchesPeer("http://tv.local/root.xml", "192.168.1.20"))
    }

    @Test fun probeIsReadOnlyAndValidatesService() {
        assertTrue(rendererTransportProbeBody(service)!!.contains("GetTransportInfo"))
        assertNull(rendererTransportProbeBody("invalid"))
    }

    @Test fun acceptsKnownTransportStateOnly() {
        fun response(state: String) = """<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"><s:Body><u:GetTransportInfoResponse xmlns:u="$service"><CurrentTransportState>$state</CurrentTransportState></u:GetTransportInfoResponse></s:Body></s:Envelope>"""
        assertEquals("STOPPED", parseRendererTransportState(response("STOPPED"), service))
        assertNull(parseRendererTransportState(response("UNKNOWN"), service))
        assertNull(parseRendererTransportState(response("PLAYING"), "wrong"))
        assertNull(parseRendererTransportState("<!DOCTYPE root>" + response("PLAYING"), service))
    }
}
