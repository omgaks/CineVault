package com.sole.cinevault.network

import org.junit.Assert.*
import org.junit.Test

class DlnaPositionInfoTest {
    private val service = "urn:schemas-upnp-org:service:AVTransport:1"
    private val uri = "http://192.168.1.2:8080/cast/movie?token=private-test-token"

    private fun response(body: String, action: String = "GetPositionInfo", ns: String = service) =
        """<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"><s:Body><u:${action}Response xmlns:u="$ns">$body</u:${action}Response></s:Body></s:Envelope>"""

    private fun fields(time: String = "00:48:32", duration: String = "02:08:45", track: String = uri) =
        "<TrackURI>$track</TrackURI><RelTime>$time</RelTime><TrackDuration>$duration</TrackDuration>"

    @Test fun parsesWholeAndFractionalSeconds() {
        assertEquals(0L, parseDlnaTimeMs("00:00:00"))
        assertEquals(2912000L, parseDlnaTimeMs("00:48:32"))
        assertEquals(3723100L, parseDlnaTimeMs("1:02:03.1"))
        assertEquals(3723120L, parseDlnaTimeMs("1:02:03.12"))
        assertEquals(3723123L, parseDlnaTimeMs("1:02:03.123"))
        assertEquals(360000000L, parseDlnaTimeMs("100:00:00"))
    }

    @Test fun rejectsInvalidTimes() {
        listOf("", "NOT_IMPLEMENTED", "-1:00:00", "00:60:00", "00:00:60",
            "00:00:00.1234", "1:2:3", "1000000000:00:00", "00:00:00x").forEach {
            assertNull(it, parseDlnaTimeMs(it))
        }
    }

    @Test fun parsesPositionAndDuration() {
        val info = parseDlnaPositionInfo(response(fields()), service)!!
        assertEquals(2912000L, info.positionMs)
        assertEquals(7725000L, info.durationMs)
        assertEquals(uri, info.trackUri)
        assertFalse(info.toString().contains("private-test-token"))
    }

    @Test fun handlesUnknownDurationAndClampsPosition() {
        listOf("NOT_IMPLEMENTED", "00:00:00", "invalid").forEach {
            val info = parseDlnaPositionInfo(response(fields(duration = it)), service)!!
            assertNull(info.durationMs)
            assertEquals(2912000L, info.positionMs)
        }
        assertEquals(1000L, parseDlnaPositionInfo(response(fields(duration = "00:00:01")), service)?.positionMs)
    }

    @Test fun rejectsMissingOrAmbiguousIdentityAndPosition() {
        listOf(fields(track = ""), fields(track = "NOT_IMPLEMENTED"),
            fields(track = "x".repeat(4097)), fields(time = "NOT_IMPLEMENTED"),
            fields() + "<TrackURI>other</TrackURI>",
            fields() + "<RelTime>00:00:01</RelTime>",
            "<Wrapper>${fields()}</Wrapper>").forEach {
            assertNull(parseDlnaPositionInfo(response(it), service))
        }
    }

    @Test fun rejectsWrongOrUnsafeSoapResponses() {
        assertNull(parseDlnaPositionInfo(response(fields(), action = "GetMediaInfo"), service))
        assertNull(parseDlnaPositionInfo(response(fields(), ns = "urn:wrong"), service))
        assertNull(parseDlnaPositionInfo("<broken", service))
        assertNull(parseDlnaPositionInfo("<!DOCTYPE x [<!ENTITY e SYSTEM 'file:///etc/passwd'>]>" + response(fields()), service))
        assertNull(parseDlnaPositionInfo(response(fields() + " ".repeat(65536)), service))
    }
}
