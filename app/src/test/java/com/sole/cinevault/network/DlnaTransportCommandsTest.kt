package com.sole.cinevault.network

import org.junit.Assert.*
import org.junit.Test

class DlnaTransportCommandsTest {
    private val service = "urn:schemas-upnp-org:service:AVTransport:1"
    private fun envelope(body: String) = """<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"><s:Body>$body</s:Body></s:Envelope>"""

    @Test fun acceptsMatchingAcknowledgementOnly() {
        val response = envelope("""<u:PlayResponse xmlns:u="$service"/>""")
        assertTrue(validateDlnaCommandResponse(response, service, "Play"))
        assertFalse(validateDlnaCommandResponse(response, service, "Stop"))
        assertFalse(validateDlnaCommandResponse(response, service + "0", "Play"))
    }

    @Test fun rejectsFaultsAndAmbiguousResponses() {
        assertFalse(validateDlnaCommandResponse(envelope("<s:Fault/>"), service, "Play"))
        assertFalse(validateDlnaCommandResponse("", service, "Play"))
        val ack = """<u:PlayResponse xmlns:u="$service"/>"""
        assertFalse(validateDlnaCommandResponse(envelope(ack + ack), service, "Play"))
        assertFalse(validateDlnaCommandResponse("<!DOCTYPE root>" + envelope(ack), service, "Play"))
        assertFalse(validateDlnaCommandResponse(ack, service, "Play"))
    }
}
