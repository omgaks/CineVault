package com.sole.cinevault.network

import org.junit.Assert.*
import org.junit.Test

class DlnaPlaybackConfirmationTest {
    private val service = "urn:schemas-upnp-org:service:AVTransport:1"
    private val expected = "http://192.168.1.2:8080/cast/movie?token=test"

    @Test fun requiresMatchingIdentityOnBothSidesOfStateQuery() {
        assertTrue(confirmsDlnaPlayback(expected, expected, "PLAYING", expected))
        assertFalse(confirmsDlnaPlayback(expected, expected, "TRANSITIONING", expected))
        assertFalse(confirmsDlnaPlayback(expected, expected, "PLAYING", "other"))
        assertFalse(confirmsDlnaPlayback(expected, null, "PLAYING", expected))
        assertFalse(confirmsDlnaPlayback(expected, expected, "PAUSED_PLAYBACK", expected))
    }

    @Test fun parsesOnlyMatchingMediaResponse() {
        fun response(body: String) = """<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"><s:Body><u:GetMediaInfoResponse xmlns:u="$service">$body</u:GetMediaInfoResponse></s:Body></s:Envelope>"""
        assertEquals(expected, parseDlnaCurrentUri(response("<CurrentURI>$expected</CurrentURI>"), service))
        assertNull(parseDlnaCurrentUri(response("<CurrentURI/>"), service))
        assertNull(parseDlnaCurrentUri(response("<CurrentURI>a</CurrentURI><CurrentURI>b</CurrentURI>"), service))
        assertNull(parseDlnaCurrentUri(response("<OtherURI>$expected</OtherURI>"), service))
    }
}
