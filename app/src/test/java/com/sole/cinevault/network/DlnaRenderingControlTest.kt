package com.sole.cinevault.network

import org.junit.Assert.*
import org.junit.Test

class DlnaRenderingControlTest {
    private val service = "urn:schemas-upnp-org:service:RenderingControl:1"
    private fun response(action: String, fields: String) =
        """<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"><s:Body><u:${action}Response xmlns:u="$service">$fields</u:${action}Response></s:Body></s:Envelope>"""

    @Test fun acceptsValidVolumeBoundaries() {
        listOf(0, 42, 100).forEach {
            assertEquals(it, parseDlnaVolume(response("GetVolume", "<CurrentVolume>$it</CurrentVolume>"), service))
        }
    }

    @Test fun rejectsInvalidVolumes() {
        listOf("-1", "101", "NaN", "1.5", "999999999999", "").forEach {
            assertNull(parseDlnaVolume(response("GetVolume", "<CurrentVolume>$it</CurrentVolume>"), service))
        }
    }

    @Test fun acceptsMuteBooleanVariants() {
        listOf("1", "true", "TRUE").forEach {
            assertEquals(true, parseDlnaMute(response("GetMute", "<CurrentMute>$it</CurrentMute>"), service))
        }
        listOf("0", "false", "FALSE").forEach {
            assertEquals(false, parseDlnaMute(response("GetMute", "<CurrentMute>$it</CurrentMute>"), service))
        }
    }

    @Test fun rejectsUnknownMuteValues() {
        listOf("2", "-1", "yes", "").forEach {
            assertNull(parseDlnaMute(response("GetMute", "<CurrentMute>$it</CurrentMute>"), service))
        }
    }

    @Test fun rejectsMissingAndDuplicateFields() {
        assertNull(parseDlnaVolume(response("GetVolume", ""), service))
        assertNull(parseDlnaVolume(response("GetVolume", "<CurrentVolume>1</CurrentVolume><CurrentVolume>2</CurrentVolume>"), service))
        assertNull(parseDlnaMute(response("GetMute", ""), service))
        assertNull(parseDlnaMute(response("GetMute", "<CurrentMute>1</CurrentMute><CurrentMute>0</CurrentMute>"), service))
    }

    @Test fun rejectsMalformedWrongActionAndWrongService() {
        assertNull(parseDlnaVolume("<broken", service))
        assertNull(parseDlnaMute("<broken", service))
        assertNull(parseDlnaVolume(response("GetMute", "<CurrentVolume>50</CurrentVolume>"), service))
        assertNull(parseDlnaMute(response("GetMute", "<CurrentMute>1</CurrentMute>"), service.replace(":1", ":2")))
    }

    @Test fun rejectsDoctypeAndOversizedResponses() {
        val xml = response("GetVolume", "<CurrentVolume>50</CurrentVolume>")
        assertNull(parseDlnaVolume("<!DOCTYPE root>" + xml, service))
        assertNull(parseDlnaVolume(xml + " ".repeat(65536), service))
    }
}
