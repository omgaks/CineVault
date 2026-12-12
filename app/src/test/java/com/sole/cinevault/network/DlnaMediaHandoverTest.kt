package com.sole.cinevault.network

import com.sole.cinevault.casting.CastReceiverMedia
import org.junit.Assert.*
import org.junit.Test

class DlnaMediaHandoverTest {
    private val service = "urn:schemas-upnp-org:service:AVTransport:1"
    private val token = "a".repeat(64)
    private val url = "http://192.168.1.2:8080/cast/movie?token=$token"

    @Test fun buildsEscapedMetadataAndRedactsDebugOutput() {
        val result = prepareDlnaMediaHandover(service, CastReceiverMedia(url, "video/mp4"), "A & B <Movie>")!!
        assertTrue(result.soapAction.contains("#SetAVTransportURI"))
        assertTrue(result.body.contains(url))
        assertTrue(result.body.contains("A &amp;amp; B &amp;lt;Movie&amp;gt;"))
        assertTrue(result.body.contains("http-get:*:video/mp4:*"))
        assertFalse(result.toString().contains(token))
    }

    @Test fun rejectsUnscopedOrInvalidMedia() {
        assertNull(prepareDlnaMediaHandover(service, CastReceiverMedia("http://192.168.1.2:8080/movie", "video/mp4"), "Movie"))
        assertNull(prepareDlnaMediaHandover(service, CastReceiverMedia(url, "text/html"), "Movie"))
        assertNull(prepareDlnaMediaHandover("invalid", CastReceiverMedia(url, "video/mp4"), "Movie"))
        assertNull(prepareDlnaMediaHandover(service, CastReceiverMedia(url + "&extra=1", "video/mp4"), "Movie"))
    }
}
